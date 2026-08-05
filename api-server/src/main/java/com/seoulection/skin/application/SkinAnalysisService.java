package com.seoulection.skin.application;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.common.security.UserRole;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinAnalysisRawRepository;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 피부 분석 유스케이스의 orchestration 진입점.
 *
 * <p>분석기는 "분석"만 담당하고, "원본 보관" 같은 부수효과(저장)는 이 서비스가 묶는다.
 * 외부 원본이 있을 때만 원본 저장소에 보관한다(원본이 없는 Mock은 건너뜀).
 *
 * <p>저장 순서는 "원본(Mongo) 먼저 → 가공(Postgres) 다음". 원본 저장이 실패하면 고아 원본 없이 끝나고,
 * 원본만 저장되고 가공이 실패하면 고아 원본만 남아 무해하다(재처리로 회수 가능).
 *
 * <p><b>알려진 한계(의도된 트레이드오프):</b> Mongo·Postgres 두 저장소는 하나의 트랜잭션으로 묶지 않는다
 * (2PC는 MVP에 과설계). 가공 리포트 저장이 실패하면 예외가 그대로 올라가 사용자는 500을 받는다 —
 * 저장 못 한 결과를 "성공"으로 위장하지 않기 위함이다("저장됨" 계약 보호). 남은 고아 원본은 무해하며
 * 추후 배치 재처리로 회수한다. 정합성 요구가 실제로 생기면 outbox/재시도로 승격할 것.
 *
 * <p>저장소는 도메인 포트({@link SkinReportRepository}/{@link SkinAnalysisRawRepository})에만
 * 의존하고 JPA/Mongo 구현은 모른다.
 */
@Service
@RequiredArgsConstructor
public class SkinAnalysisService {

    private final SkinAnalyzer skinAnalyzer;
    private final SkinAnalysisRawRepository rawRepository;
    private final SkinReportRepository skinReportRepository;
    private final RateLimiter rateLimiter;

    @Value("${skin.analyze.rate-limit.user.limit}")
    private int userLimit;
    @Value("${skin.analyze.rate-limit.user.window}")
    private Duration userWindow;
    @Value("${skin.analyze.rate-limit.guest.limit}")
    private int guestLimit;
    @Value("${skin.analyze.rate-limit.guest.window}")
    private Duration guestWindow;

    /**
     * @param role 게스트와 정식 사용자의 <b>한도가 다르기 때문에</b> 필요하다. {@code UserRole}은
     *             {@code common.security}의 횡단 타입이라 application이 import해도 계층 방향을 거스르지 않는다
     *             (컨트롤러가 {@code AuthenticatedUser}를 통째로 넘기지 않는 것은 의도다 — 인증 주체가
     *             도메인 깊숙이 들어오면 그걸 쓰는 코드가 늘어난다).
     */
    public SkinAnalysisReportResult analyze(byte[] imageData, Long userId, UserRole role) {
        // ⚠️ 분석 <b>전에</b> 센다. 분석 뒤에 세면 이미 유료 API를 부른 뒤라 막는 의미가 없다.
        consumeQuota(userId, role);

        SkinAnalysisResult result = skinAnalyzer.analyze(imageData);

        // 1) 원본(있으면) → 원본 저장소 먼저. 부여된 id를 가공 행이 가리킨다(원본 없는 Mock은 rawId=null).
        String rawId = null;
        if (result.rawResponse() != null) {
            SkinAnalysisRaw savedRaw = rawRepository.save(new SkinAnalysisRaw(
                    null, result.provider(), result.analyzedAt(), result.rawResponse()));
            rawId = savedRaw.id();
        }

        // 2) 가공 11지표 + 사용자 → 리포트 저장소. categories는 dto·entity가 CategoryScore를 공유해 그대로 넘긴다.
        SkinCategoryReport report = result.report();
        SkinReport savedReport = skinReportRepository.save(SkinReport.of(
                userId, rawId,
                report.skinType(), report.skinTypeCode(),
                report.categories(), report.topConcerns(), report.analyzedAt()));

        return SkinAnalysisReportResult.of(savedReport.id(), report);
    }

    /**
     * 분석 1회를 소진한다. 한도를 넘겼으면 {@link RateLimitExceededException}(→ 429).
     *
     * <p>키를 <b>{@code userId} 기준</b>으로 잡는다. 게스트도 자기 {@code users} 행을 가지므로 같은 키
     * 체계를 쓴다 — 승격은 PK를 유지하므로 <b>게스트로 쓴 횟수가 가입 후에도 그대로 이어진다</b>
     * (별도 코드가 필요 없다. "게스트로 1회 쓰고 가입해서 2회 더"라는 우회도 자동으로 막힌다).
     *
     * <p>⚠️ <b>게스트에게 이 한도는 "1인당"이 아니라 "토큰 1개당"이다.</b> 게스트는 토큰을 새로 받을 때마다
     * {@code userId}가 새로 생기므로 카운터도 0에서 시작한다. 게스트의 실질 상한은
     * {@code AuthService.issueGuestToken}의 IP 기준 발급 제한이 정한다 — 둘은 <b>한 쌍으로만</b> 의미가 있다.
     */
    private void consumeQuota(Long userId, UserRole role) {
        boolean guest = role == UserRole.GUEST;
        int limit = guest ? guestLimit : userLimit;
        Duration window = guest ? guestWindow : userWindow;

        RateLimiter.Decision decision = rateLimiter.tryConsume("analyze:user:" + userId, limit, window);
        if (!decision.allowed()) {
            throw new RateLimitExceededException(
                    guest
                            ? "체험 분석은 1회까지예요. 회원가입하면 계속 이용할 수 있어요."
                            : "분석은 %d일에 %d회까지 가능해요.".formatted(userWindow.toDays(), limit),
                    decision.retryAfter(),
                    "분석 한도 초과: userId=%d, role=%s, limit=%d".formatted(userId, role, limit));
        }
    }
}
