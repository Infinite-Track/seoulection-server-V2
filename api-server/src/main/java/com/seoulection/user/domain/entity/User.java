package com.seoulection.user.domain.entity;

import java.time.Instant;

/**
 * 사용자 — <b>순수 도메인 엔티티</b>(영속 기술 무의존).
 *
 * <p>JPA 매핑은 {@code infrastructure.persistence.jpa.UserJpaEntity}가 담당한다.
 * {@code password}는 이미 해시된 값이며, 해싱/검증은 application(UserService)이 한다.
 *
 * @param id        저장 전에는 {@code null}(영속 시 부여). 신규 생성은 {@link #create}.
 * @param email     로그인 아이디(유니크).
 * @param password  BCrypt 해시된 비밀번호.
 * @param nickname  표시 이름.
 * @param createdAt 가입 시각.
 */
public record User(
        Long id,
        String email,
        String password,
        String nickname,
        Instant createdAt
) {

    /** 아직 저장되지 않은 신규 사용자(id 미부여). {@code hashedPassword}는 해시된 값이어야 한다. */
    public static User create(String email, String hashedPassword, String nickname) {
        return new User(null, email, hashedPassword, nickname, Instant.now());
    }

    /** 닉네임만 바꾼 새 값. record라 원본은 그대로 두고 사본을 만든다(setter 없음). */
    public User withNickname(String newNickname) {
        return new User(id, email, password, newNickname, createdAt);
    }

    /** 비밀번호만 바꾼 새 값. {@code newHashedPassword}는 <b>이미 해시된</b> 값이어야 한다. */
    public User withPassword(String newHashedPassword) {
        return new User(id, email, newHashedPassword, nickname, createdAt);
    }
}
