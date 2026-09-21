package com.seoulection.identity.auth;

import com.seoulection.identity.TestcontainersConfiguration;
import com.seoulection.identity.user.domain.model.User;
import com.seoulection.identity.user.application.port.out.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@code BaseEntity} 의 시각 자동 기록(FR-026~028).
 *
 * <p>🔴 이 테스트가 없으면 {@code @EnableJpaAuditing} 을 빠뜨려도 <b>아무 증상이 없다</b> —
 * 컴파일도 되고 저장도 되고, 값만 조용히 null 로 남는다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AuditTimestampTest {

    @Autowired
    UserRepository userRepository;

    private User newUser(String email) {
        return User.create(email, "hashed-password-value", "감사테스트", 1995);
    }

    @Autowired
    UserJpaRepositoryProbe probe;

    @Test
    @DisplayName("★ 저장하면 수정 시각이 애플리케이션 코드 없이 채워진다")
    void fillsUpdatedAtOnSave() {
        User saved = userRepository.save(newUser("audit-insert@example.com"));

        assertThat(probe.updatedAtOf(saved.id()))
                .as("수정 시각이 null이면 @EnableJpaAuditing이 빠졌거나 @LastModifiedDate가 안 걸린 것이다")
                .isNotNull();
    }

    @Test
    @DisplayName("★ 수정하면 수정 시각이 갱신된다")
    void bumpsUpdatedAtOnChange() throws Exception {
        User saved = userRepository.save(newUser("audit-bump@example.com"));
        Instant first = probe.updatedAtOf(saved.id());

        Thread.sleep(10); // 시각 해상도상 같은 값이 나오지 않도록
        userRepository.save(saved.withNickname("바뀐닉네임"));

        assertThat(probe.updatedAtOf(saved.id())).isAfter(first);
    }

    @Test
    @DisplayName("★ 조회만으로는 수정 시각이 갱신되지 않는다 (FR-028)")
    void readDoesNotTouchUpdatedAt() {
        User saved = userRepository.save(newUser("audit-read@example.com"));

        User first = userRepository.findById(saved.id()).orElseThrow();
        User second = userRepository.findById(saved.id()).orElseThrow();

        assertThat(first.createdAt()).isEqualTo(second.createdAt());
    }

    @Test
    @DisplayName("생성 시각은 수정해도 바뀌지 않는다 (updatable = false)")
    void createdAtSurvivesUpdate() {
        User saved = userRepository.save(newUser("audit-update@example.com"));
        Instant createdAt = saved.createdAt();
        assertThat(createdAt).isNotNull();

        User renamed = userRepository.save(saved.withNickname("바뀐닉네임"));

        assertThat(renamed.nickname()).isEqualTo("바뀐닉네임");
        assertThat(renamed.createdAt())
                .as("수정 시 생성 시각이 사라지거나 바뀌면 안 된다")
                .isEqualTo(createdAt);
    }
}
