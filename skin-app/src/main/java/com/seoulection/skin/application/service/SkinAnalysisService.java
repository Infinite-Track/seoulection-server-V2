package com.seoulection.skin.application.service;

import com.seoulection.common.ratelimit.RateLimitExceededException;
import com.seoulection.common.ratelimit.RateLimiter;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import com.seoulection.skin.application.port.out.SkinAnalyzer;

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
@Slf4j
@Service
@RequiredArgsConstructor
public class SkinAnalysisService {

    private final SkinAnalyzer skinAnalyzer;
    private final SkinAnalysisRawRepository rawRepository;
    private final SkinReportRepository skinReportRepository;
    private final RateLimiter rateLimiter;
    private final SurveyFeatureResolver surveyFeatureResolver;
    private final SkinScoreCombiner skinScoreCombiner;

    @Value("${skin.analyze.rate-limit.limit}")
    private int analyzeLimit;
    @Value("${skin.analyze.rate-limit.window}")
    private Duration analyzeWindow;

    /**
     * @param sharpness 프론트가 촬영 시점에 계산해 <b>선택으로</b> 함께 보낸 사진 선명도(0.0~1.0).
     *                  서버는 계산하지 않고 클라이언트 값을 품질 원자료로 저장한다. 피부 점수 병합 비중과는
     *                  분리한다.
     * @param images    정면 + (선택) 좌·우 측면. 사진이 몇 장이든 분석 1회로 센다 — 분석기 호출도 1회다.
     */
    public SkinAnalysisReportResult analyze(SkinImageSet images, Long userId, Double sharpness) {
        // ⚠️ 분석 <b>전에</b> 센다. 분석 뒤에 세면 이미 유료 API를 부른 뒤라 막는 의미가 없다.
        consumeQuota(userId);

        SkinAnalysisResult result;
        try {
            result = skinAnalyzer.analyze(images);
        } catch (SkinAnalysisException e) {
            refundQuota(e, userId);
            throw e;
        }

        // 1) 원본(있으면) → 원본 저장소 먼저. 부여된 id를 가공 행이 가리킨다(원본 없는 Mock은 rawId=null).
        //    몇 장·어느 각도로 분석했는지(poses)를 원본 옆에 남긴다 — 1장·3장 원본은 의미가 다르다.
        String rawId = null;
        if (result.rawResponse() != null) {
            SkinAnalysisRaw savedRaw = rawRepository.save(new SkinAnalysisRaw(
                    null, result.provider(), result.analyzedAt(), result.rawResponse(), images.poses()));
            rawId = savedRaw.id();
        }

        // 2) 가공 11지표 + 사용자 → 리포트 저장소. categories는 dto·entity가 CategoryScore를 공유해 그대로 넘긴다.
        SkinCategoryReport report = result.report();
        SkinReport savedReport = skinReportRepository.save(SkinReport.of(
                userId, rawId,
                report.skinType(), report.skinTypeCode(),
                report.categories(), report.topConcerns(), report.analyzedAt(),
                sharpness));

        var surveyInput = surveyFeatureResolver.resolve(userId);
        return SkinAnalysisReportResult.of(savedReport.id(), report,
                skinScoreCombiner.combine(report.categories(), surveyInput));
    }

    /**
     * 분석 1회를 소진한다. 한도를 넘겼으면 {@link RateLimitExceededException}(→ 429 + {@code Retry-After}).
     *
     * <p><b>인증이 걸려 있으니 안전하다는 것은 틀렸다.</b> 로그인한 사용자도 무제한으로 부를 수 있으면
     * 그게 곧 과금 구멍이다. 유료 외부 API 앞에는 신원 기준 한도가 반드시 있어야 한다.
     *
     * <p>키를 <b>{@code userId} 기준</b>으로 잡으므로 "1인당"이 정확히 강제된다. 분석은 로그인 필수라
     * 신원 없는 호출 경로가 없고, 따라서 <b>가입 절차가 곧 유료 호출의 관문</b>이다.
     *
     * <p>⚠️ 저장소 판정 실패는 <b>fail-closed</b>다({@code RedisRateLimiter}가 예외를 던진다).
     * fail-open이면 Redis 장애가 그대로 과금 사고가 된다.
     */
    private void consumeQuota(Long userId) {
        RateLimiter.Decision decision =
                rateLimiter.tryConsume(quotaKey(userId), analyzeLimit, analyzeWindow);
        if (!decision.allowed()) {
            throw new RateLimitExceededException(
                    "Skin analysis is limited to %2$d times every %1$d days.".formatted(analyzeWindow.toDays(), analyzeLimit),
                    decision.retryAfter(),
                    "분석 한도 초과: userId=%d, limit=%d".formatted(userId, analyzeLimit));
        }
    }

    /**
     * 분석 결과를 주지 못했으면 방금 쓴 1회를 돌려준다. 사유를 가리지 않는다 —
     * 사진 문제(얼굴 미검출·형식 거절)든 분석기 장애든, 사용자는 <b>결과 없이</b> 횟수만 잃게 된다.
     * 한도가 7일 2회라 안 돌려주면 실패 두 번으로 일주일 동안 분석을 못 한다(2026-10-13 운영에서 실제 발생).
     *
     * <p>사유를 나열하지 않고 예외 전체에 거는 이유: 새 실패 사유가 생겨도 "결과 없음 = 차감 없음"이
     * 자동으로 유지된다. 차감해야 하는 실패가 생기면 그때 여기서 제외할 것.
     *
     * <p>⚠️ 되돌림 횟수에 상한이 없다 — 실패하는 사진을 반복해 보내면 외부 API 호출도 무제한이 된다.
     * 벤더가 실패 응답(422·400)을 과금하는지 확인되면 이 정책을 다시 볼 것(2026-10-14 결정).
     *
     * <p>되돌림이 실패해도(Redis 장애) 원래 예외(사용자 안내)를 가리지 않는다 — 1회를 잃는 쪽이
     * 사용자에게 500을 주는 것보다 낫다.
     */
    private void refundQuota(SkinAnalysisException e, Long userId) {
        try {
            rateLimiter.refund(quotaKey(userId));
        } catch (RuntimeException refundFailure) {
            log.warn("분석 실패 횟수 되돌림 실패: userId={}, reason={}", userId, e.reason(), refundFailure);
        }
    }

    private static String quotaKey(Long userId) {
        return "analyze:user:" + userId;
    }
}
