package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisRequestResult;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.enums.SkinType;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 모델 워커의 완료 이벤트({@code skin.analysis.completed.v1})로 <b>리포트를 만든다</b> — 자체 모델 경로의 리포트 생성 지점.
 *
 * <p>성공이면:
 * <ol>
 *   <li>이벤트 본문을 모델 원문으로 Mongo 에 남긴다(provider=model, 요청 id·모델 버전·실제 쓴 사진 방향 포함). 부위별 결과는 여기에만
 *       남는다. AILabTools 그림자 원문과
 *       {@code requestId} 로 묶여 비교 자료가 된다.</li>
 *   <li>부위별 등급({@code metrics})을 모공·주름·색소 점수로 바꾸고({@link ModelReportMapper}), 피부 타입은 설문({@code SKIN_TYPE_CHECK})에서
 *       채워 {@code skin_report}(provider=model) 를 저장한다. 설문이 "모름"이거나 없으면 피부 타입은 비운다.</li>
 *   <li>요청 행에 리포트 id 와, 상태 조회가 돌려줄 본문(설문과 합친 최종 리포트)을 남긴다.</li>
 * </ol>
 * 실패면 실패 코드를 남긴다(SSE 로 실패 본문을 보낸다).
 *
 * <p>Mongo 저장은 트랜잭션 밖이라 Postgres 가 실패하면 원문이 고아로 남는다 — 동기 경로와 같은 트레이드오프(무해, 재시도 때
 * 하나 더 생길 뿐). 같은 이벤트가 두 번 와도(최소 1회 전달) 이미 끝난 요청은 건너뛴다.
 *
 * <p>모르는 requestId 는 경고 로그만 남기고 건너뛴다. 요청 행은 발행 전에 커밋되므로(요청 서비스) 우리 요청이면 항상 있다 —
 * 없다면 워커 점검용 테스트 메시지이거나 탈퇴로 지워진 요청이다. 예전에는 예외로 올렸는데, 기본 오류 처리가 리스너를 멈추는
 * 방식이라 테스트 메시지 하나(test-0834, 2026-10-21)로 모든 회원의 완료 처리가 멈췄다. 처리할 대상이 없는 메시지라 버려도 잃는 게 없다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkinAnalysisCompletionService {

    static final String PROVIDER = PhotoAnalysisProvider.MODEL.code();

    private final SkinAnalysisRequestJpaRepository requests;
    private final SkinAnalysisRawRepository rawRepository;
    private final SkinReportRepository reportRepository;
    private final SurveyFeatureResolver surveyFeatureResolver;
    private final SkinScoreCombiner skinScoreCombiner;
    private final ModelReportMapper modelReportMapper;
    private final ObjectMapper objectMapper;

    /**
     * @return 갱신된 요청. {@code resultPayload} 가 상태 조회가 돌려줄 본문이다. 모르는 requestId 면 빈 값(건너뜀).
     */
    @Transactional
    public Optional<SkinAnalysisRequestJpaEntity> complete(AnalysisCompletedV1 event, String payload) {
        var found = requests.findById(event.requestId());
        if (found.isEmpty()) {
            log.warn("모르는 분석 요청의 완료 이벤트 — 건너뛴다(테스트 메시지이거나 탈퇴로 지워진 요청): requestId={} status={}",
                    event.requestId(), event.status());
            return Optional.empty();
        }
        var request = found.get();
        if (!request.isPending()) {
            log.info("이미 끝난 요청에 완료 이벤트가 다시 왔다 — 건너뛴다: requestId={} status={}",
                    event.requestId(), request.getStatus());
            return Optional.of(request);
        }

        // 계약 0.7.0 — 워커는 occurredAt 을 싣지 않는다. 없으면 받은 시각을 분석 시각으로 쓴다.
        Instant completedAt = event.occurredAt() != null ? event.occurredAt() : Instant.now();
        if (event.status() == AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED) {
            succeed(request, event, payload, completedAt);
        } else {
            String reason = event.failureReason() == null ? null : event.failureReason().name();
            request.fail(reason, toJson(SkinAnalysisRequestResult.failed(event.requestId(), reason)), completedAt);
        }
        return Optional.of(requests.save(request));
    }

    private void succeed(SkinAnalysisRequestJpaEntity request, AnalysisCompletedV1 event, String payload,
                         Instant completedAt) {
        // 1) 모델 원문 → Mongo 먼저(동기 경로와 같은 순서). 부여된 id 를 리포트가 가리킨다.
        SkinAnalysisRaw raw = rawRepository.save(new SkinAnalysisRaw(
                null, PROVIDER, event.modelVersion(), event.requestId(), completedAt,
                org.bson.Document.parse(payload), usedViews(event, request)));

        // 2) 등급 → 점수, 피부 타입 ← 설문. 설문 값 자체는 저장하지 않는다(조회 때 합친다).
        var survey = surveyFeatureResolver.resolve(request.getUserId());
        SkinReport report = reportRepository.save(SkinReport.of(
                request.getUserId(), raw.id(), PROVIDER, event.modelVersion(),
                knownSkinTypeCode(survey.skinTypeCode()),
                modelReportMapper.toCategories(event),
                completedAt, request.getPhotoSharpness()));

        // 3) 상태 조회용 본문은 동기 /analyze 응답과 같은 리포트 형태.
        var result = SkinAnalysisReportResult.from(report, skinScoreCombiner.combine(report.categories(), survey));
        request.succeed(report.id(), toJson(SkinAnalysisRequestResult.succeeded(event.requestId(), result)),
                completedAt);
    }

    /** 모델이 실제로 쓴 사진 방향(usedViews). 안 왔으면 요청에 들어간 방향으로 — 3장을 보냈어도 모델이 한 장을 버렸을 수 있다. */
    private static List<String> usedViews(AnalysisCompletedV1 event, SkinAnalysisRequestJpaEntity request) {
        if (event.usedViews() == null || event.usedViews().isEmpty()) {
            return request.getPoses();
        }
        return event.usedViews().stream().map(Enum::name).toList();
    }

    /** 설문의 피부 타입 코드가 enum 에 있을 때만 쓴다 — "not_sure" 같은 값은 비운다. */
    static String knownSkinTypeCode(String code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(SkinType.values()).anyMatch(t -> t.code().equals(code)) ? code : null;
    }

    private String toJson(SkinAnalysisRequestResult result) {
        return objectMapper.writeValueAsString(result);
    }
}
