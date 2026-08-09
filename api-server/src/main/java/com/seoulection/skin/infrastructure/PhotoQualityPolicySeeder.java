package com.seoulection.skin.infrastructure;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 사진 품질 정책의 <b>초기 시드</b> — {@code SurveyMasterDataSeeder}와 같은 이유·같은 방식이다
 * (Flyway 없음, {@code ddl-auto=update}, {@code ON CONFLICT DO NOTHING}으로 어드민의 수정을 절대
 * 덮어쓰지 않는다).
 */
@Component
@RequiredArgsConstructor
public class PhotoQualityPolicySeeder implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        jdbcTemplate.update("""
                insert into photo_quality_policy (id, default_photo_weight)
                values (1, 0.3)
                on conflict (id) do nothing""");
    }
}
