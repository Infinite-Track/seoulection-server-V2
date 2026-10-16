package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisRequestedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisRequestResult;
import com.seoulection.skin.application.port.out.SkinImageStorage;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class SkinAnalysisRequestService {

    private final SkinImageStorage imageStorage;
    private final SkinAnalysisRequestJpaRepository requests;
    private final KafkaTemplate<String, Object> kafka;

    public SkinAnalysisRequestResult request(SkinImageSet images, Long userId, Double sharpness) {
        String requestId = UUID.randomUUID().toString();
        var stored = imageStorage.store(requestId, images);
        try {
            requests.saveAndFlush(new SkinAnalysisRequestJpaEntity(requestId, userId));
            var eventImages = stored.stream()
                    .map(image -> new AnalysisRequestedV1.AnalysisRequestedV1ImagesItem(
                            AnalysisRequestedV1.AnalysisRequestedV1ImagesItemPose.valueOf(image.pose()),
                            image.bucket(), image.key()))
                    .toList();
            var event = new AnalysisRequestedV1(
                    UUID.randomUUID().toString(),
                    AnalysisRequestedV1.EVENT_TYPE,
                    AnalysisRequestedV1.SCHEMA_VERSION,
                    Instant.now(),
                    requestId,
                    userId.toString(),
                    eventImages,
                    sharpness);
            kafka.send(AnalysisRequestedV1.TOPIC, requestId, event).get(10, TimeUnit.SECONDS);
            return SkinAnalysisRequestResult.pending(requestId);
        } catch (Exception exception) {
            requests.deleteById(requestId);
            imageStorage.delete(stored);
            throw new IllegalStateException("Failed to create skin analysis request", exception);
        }
    }
}
