package com.seoulection.skin.infrastructure.persistence.jpa;

import com.seoulection.TestcontainersConfiguration;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.repository.SkinReportRepository;
import com.seoulection.skin.domain.vo.CategoryScore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 가공 리포트(Postgres) 저장소 어댑터({@code SkinReportRepositoryImpl}) 검증.
 * 도메인 포트({@link SkinReportRepository})로 주입받아 도메인 엔티티 왕복을 확인한다.
 * SeoulectionApplicationTests와 동일한 컨텍스트 설정이라 Testcontainers 컨테이너를 캐시 공유한다.
 *
 * <p>핵심 목적: jsonb 컬럼(categories/topConcerns)이 Hibernate의 Jackson 3 FormatMapper로
 * 라운드트립(저장→조회)되어 record 리스트까지 그대로 복원되는지 = 매핑이 런타임에 실제로 동작하는지.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class SkinReportRepositoryTest {

    @Autowired
    SkinReportRepository repository;

    @Test
    @DisplayName("가공 리포트를 저장하면 id가 부여되고 jsonb 카테고리/고민이 라운드트립으로 보존된다")
    void saveAndFind_roundTripsJsonbColumns() {
        List<CategoryScore> categories = List.of(
                new CategoryScore("water_score", "수분", 0.8),
                new CategoryScore("oily_intensity_score", "유분", 0.3));

        SkinReport saved = repository.save(SkinReport.of(
                42L, "rawid123", "중성", "normal",
                categories, List.of("oily_intensity_score"),
                Instant.parse("2026-06-29T00:00:00Z"), 0.82));
        assertNotNull(saved.id());

        SkinReport found = repository.findById(saved.id()).orElseThrow();
        assertEquals(42L, found.userId());
        assertEquals("rawid123", found.rawId());
        assertEquals("normal", found.skinTypeCode());
        assertEquals(0.82, found.photoSharpness());

        // jsonb 라운드트립: record 리스트가 순서·필드까지 그대로 복원되는지
        assertEquals(2, found.categories().size());
        assertEquals("water_score", found.categories().get(0).key());
        assertEquals(0.3, found.categories().get(1).score());
        assertEquals("유분", found.categories().get(1).label());
        assertEquals(List.of("oily_intensity_score"), found.topConcerns());
    }

    @Test
    @DisplayName("photoSharpness가 없는(null) 분석도 그대로 저장·복원된다 — 프론트가 선명도를 안 보낸 경로")
    void saveAndFind_photoSharpnessNull_roundTrips() {
        SkinReport saved = repository.save(SkinReport.of(
                43L, null, "건성", "dry",
                List.of(new CategoryScore("water_score", "수분", 0.5)), List.of(),
                Instant.parse("2026-06-29T00:00:00Z"), null));

        SkinReport found = repository.findById(saved.id()).orElseThrow();
        assertEquals(43L, found.userId());
        assertNull(found.photoSharpness());
    }
}
