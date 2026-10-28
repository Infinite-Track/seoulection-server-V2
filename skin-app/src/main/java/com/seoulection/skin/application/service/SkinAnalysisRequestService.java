package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisRequestedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisRequestResult;
import com.seoulection.skin.application.dto.result.SkinImageUploadResult;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 비동기 피부 분석 요청 — 자체 모델(Kafka 워커)에게 사진을 넘긴다. 리포트는 여기서 만들지 않는다.
 *
 * <ol>
 *   <li>사진을 private S3 에 올리고, 요청 행(PENDING, 선명도 포함)을 커밋한 뒤 {@code skin.analysis.requested.v1} 을 발행한다.
 *       모델 워커의 결과는 완료 이벤트로 돌아온다({@link SkinAnalysisCompletionService}).</li>
 *   <li>그림자 분석기가 설정돼 있으면(전환기의 AILabTools) 같은 사진을 백그라운드로 한 번 더 분석해 원문만 Mongo 에 남긴다
 *       ({@link ShadowSkinAnalysisService}). 응답에는 영향 없다.</li>
 * </ol>
 *
 * <p>1)이 실패하면 요청 행·S3 객체를 되돌린 뒤 예외를 올린다.
 */
@Service
@RequiredArgsConstructor
public class SkinAnalysisRequestService {

    private final SkinImageStorage imageStorage;
    private final SkinAnalysisRequestJpaRepository requests;
    private final KafkaTemplate<String, Object> kafka;
    private final ShadowSkinAnalysisService shadow;

    public SkinAnalysisRequestResult request(SkinImageSet images, Long userId, Double sharpness) {
        String requestId = UUID.randomUUID().toString();
        var stored = imageStorage.store(requestId, images);
        var result = createRequest(requestId, stored, userId, sharpness);
        shadow.submit(requestId, images);
        return result;
    }

    /** 사진 바이트를 Gateway와 skin-app으로 다시 보내지 않고, S3 직접 업로드를 시작한다. */
    public SkinImageUploadResult prepareUpload(Long userId) {
        var reservation = imageStorage.prepareUpload(userId);
        var uploads = reservation.uploads().stream()
                .map(upload -> new SkinImageUploadResult.UploadTarget(
                        upload.pose(), upload.uploadUrl(), upload.contentType()))
                .toList();
        return new SkinImageUploadResult(reservation.uploadId(), reservation.expiresAt(), uploads);
    }

    /** 직접 업로드된 세 객체를 확인한 뒤 DB 요청 행과 Kafka 이벤트만 만든다. */
    public SkinAnalysisRequestResult requestUploaded(String uploadId, Long userId, Double sharpness) {
        var stored = imageStorage.confirmUpload(userId, uploadId);
        return createRequest(UUID.randomUUID().toString(), stored, userId, sharpness);
    }

    private SkinAnalysisRequestResult createRequest(String requestId, List<SkinImageStorage.StoredImage> stored,
                                                    Long userId, Double sharpness) {
        try {
            var poses = stored.stream().map(SkinImageStorage.StoredImage::pose).toList();
            requests.saveAndFlush(new SkinAnalysisRequestJpaEntity(requestId, userId, sharpness, poses));
            var eventImages = toEventImages(stored);
            // 계약 0.5.0 부터 sharpness 는 이벤트에 싣지 않는다 — 요청 행이 들고 있다가 리포트가 만들어질 때 옮긴다.
            var event = new AnalysisRequestedV1(
                    UUID.randomUUID().toString(),
                    AnalysisRequestedV1.EVENT_TYPE,
                    AnalysisRequestedV1.SCHEMA_VERSION,
                    Instant.now(),
                    requestId,
                    userId.toString(),
                    eventImages);
            kafka.send(AnalysisRequestedV1.TOPIC, requestId, event).get(10, TimeUnit.SECONDS);
        } catch (Exception exception) {
            requests.deleteById(requestId);
            imageStorage.delete(stored);
            throw new IllegalStateException("Failed to create skin analysis request", exception);
        }
        return SkinAnalysisRequestResult.pending(requestId);
    }

    /**
     * 계약 0.7.0 — 방향 키 객체 {@code {"front": "s3://…", "left": …, "right": …}}. 모델 워커와 처음 합의한 모양이다
     * (0.6.0 까지 계약이 {@code [{pose, bucket, key}]} 배열로 잘못 적혀 있어, 워커가 모든 요청을 MODEL_ERROR 로 실패시켰다).
     * 측면을 안 찍었으면 left·right 는 null 이고, 직렬화에서 빠지거나 null 로 나가도 워커는 "없음"으로 읽는다.
     */
    static AnalysisRequestedV1.AnalysisRequestedV1Images toEventImages(List<SkinImageStorage.StoredImage> stored) {
        Map<String, String> uris = stored.stream().collect(Collectors.toMap(
                SkinImageStorage.StoredImage::pose,
                image -> "s3://%s/%s".formatted(image.bucket(), image.key())));
        return new AnalysisRequestedV1.AnalysisRequestedV1Images(uris.get("front"), uris.get("left"), uris.get("right"));
    }
}
