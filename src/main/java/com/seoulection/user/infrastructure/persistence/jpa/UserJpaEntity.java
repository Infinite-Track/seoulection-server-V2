package com.seoulection.user.infrastructure.persistence.jpa;

import com.seoulection.user.domain.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 사용자(Postgres)의 <b>영속성 엔티티</b>. 순수 도메인 {@link User}과 분리해 JPA 매핑을 가둔다.
 */
@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private String nickname;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private UserJpaEntity(Long id, String email, String password, String nickname, Instant createdAt) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.nickname = nickname;
        this.createdAt = createdAt;
    }

    static UserJpaEntity fromDomain(User u) {
        return new UserJpaEntity(u.id(), u.email(), u.password(), u.nickname(), u.createdAt());
    }

    User toDomain() {
        return new User(id, email, password, nickname, createdAt);
    }
}
