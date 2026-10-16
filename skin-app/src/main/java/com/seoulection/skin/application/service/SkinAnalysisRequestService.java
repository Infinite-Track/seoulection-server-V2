package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisRequestedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisRequestResult;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 비동기 피부 분석 요청 — 동기 분석 <b>위에</b> 모델 워커 요청을 얹는다.
 *
 * <ol>
 *   <li>동기 경로와 똑같이 분석한다({@link SkinAnalysisService#analyze}: 횟수 차감 → AILabTools → Mongo 원문 → {@code skin_report}).
 *       유료 호출이므로 한도도 그대로 적용된다.</li>
 *   <li>사진을 private S3 에 올리고, 요청 행에 1)의 리포트 id 를 적어 커밋한 뒤 {@code skin.analysis.requested.v1} 을 발행한다.
 *       모델 워커의 결과는 완료 이벤트로 돌아와 그 리포트의 model_* 컬럼에 붙는다({@link SkinAnalysisCompletionService}).</li>
 * </ol>
 *
 * <p>2)가 실패하면 요청 행·S3 객체는 되돌리고 예외를 올린다. 1)의 리포트는 <b>남긴다</b> — 이미 돈을 낸 유효한 분석이라
 * 사용자 프로필에서 볼 수 있어야 한다. 사용자는 500 을 받지만 "내 피부 프로필"에는 결과가 있다.
 */
@Service
@RequiredArgsConstructor
public class SkinAnalysisRequestService {

    private final SkinAnalysisService skinAnalysisService;
    private final SkinImageStorage imageStorage;
    private final SkinAnalysisRequestJpaRepository requests;
    private final KafkaTemplate<String, Object> kafka;

    public SkinAnalysisRequestResult request(SkinImageSet images, Long userId, Double sharpness) {
        // 1) 동기 분석 — 한도·AILabTools·원문·리포트. 실패(한도 초과·얼굴 미검출 등)는 그대로 올라간다(모델 요청도 안 만든다).
        SkinAnalysisReportResult report = skinAnalysisService.analyze(images, userId, sharpness);

        // 2) 모델 워커 요청
        String requestId = UUID.randomUUID().toString();
        var stored = imageStorage.store(requestId, images);
        try {
            requests.saveAndFlush(new SkinAnalysisRequestJpaEntity(requestId, userId, report.skinReportId()));
            var eventImages = stored.stream()
                    .map(image -> new AnalysisRequestedV1.AnalysisRequestedV1ImagesItem(
                            AnalysisRequestedV1.AnalysisRequestedV1ImagesItemPose.valueOf(image.pose()),
                            image.bucket(), image.key()))
                    .toList();
            // 계약 0.5.0 부터 sharpness 는 이벤트에 싣지 않는다 — 사진 품질 원자료는 1)의 리포트(photo_sharpness)에만 남는다.
            var event = new AnalysisRequestedV1(
                    UUID.randomUUID().toString(),
                    AnalysisRequestedV1.EVENT_TYPE,
                    AnalysisRequestedV1.SCHEMA_VERSION,
                    Instant.now(),
                    requestId,
                    userId.toString(),
                    eventImages);
            kafka.send(AnalysisRequestedV1.TOPIC, requestId, event).get(10, TimeUnit.SECONDS);
            return SkinAnalysisRequestResult.pending(requestId, report);
        } catch (Exception exception) {
            requests.deleteById(requestId);
            imageStorage.delete(stored);
            throw new IllegalStateException("Failed to create skin analysis request", exception);
        }
    }
}
