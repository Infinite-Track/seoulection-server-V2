package com.seoulection.skin.infrastructure.persistence.mongo;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.skin.domain.entity.SkinAnalysisRaw;
import com.seoulection.skin.domain.repository.SkinAnalysisRawRepository;
import org.bson.Document;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 원본 보관소(Mongo) 저장소 어댑터({@code SkinAnalysisRawRepositoryImpl}) 검증.
 * 도메인 포트({@link SkinAnalysisRawRepository})로 주입받아 무손실 왕복을 확인한다.
 * SeoulectionApplicationTests와 동일한 컨텍스트 설정이라 Testcontainers 컨테이너를 캐시 공유한다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SkinAnalysisRawRepositoryTest {

    @Autowired
    SkinAnalysisRawRepository repository;

    @Test
    @DisplayName("원본을 저장하면 id가 부여되고, 매핑하지 않은 중첩 필드까지 무손실로 보존된다")
    void saveAndFind_preservesUnmappedFields() {
        // 우리가 8카테고리로 줄이며 모델링하지 않은 필드(unknown_future_field)를 일부러 섞는다.
        Document raw = Document.parse(
                "{\"request_id\":\"abc\",\"result\":{\"score_info\":{\"wrinkle_score\":92,\"unknown_future_field\":7}}}");
        Instant when = Instant.parse("2026-06-28T00:00:00Z"); // 밀리초 정밀도(BSON Date)와 일치하도록 정수 초

        SkinAnalysisRaw saved = repository.save(new SkinAnalysisRaw(null, "ailabtools", when, raw));
        assertNotNull(saved.id());          // Mongo가 _id를 부여
        assertTrue(!saved.id().isBlank());

        SkinAnalysisRaw found = repository.findById(saved.id()).orElseThrow();
        assertEquals("ailabtools", found.provider());
        assertEquals(when, found.analyzedAt());

        // 핵심: 매핑하지 않은 중첩 필드까지 원본 그대로 살아있는지 = 무손실 보존 검증
        Document scoreInfo = found.rawResponse()
                .get("result", Document.class)
                .get("score_info", Document.class);
        assertEquals(7, scoreInfo.getInteger("unknown_future_field").intValue());
    }
}
