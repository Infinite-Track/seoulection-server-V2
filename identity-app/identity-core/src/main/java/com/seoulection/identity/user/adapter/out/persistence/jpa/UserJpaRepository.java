package com.seoulection.identity.user.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Spring Data JPA 리포지토리(영속성 엔티티 전용, 내부용).
 * 도메인 포트 {@code UserRepository}는 {@link UserRepositoryImpl}이 이걸 감싸 구현한다.
 */
interface UserJpaRepository extends JpaRepository<UserJpaEntity, Long> {

    Optional<UserJpaEntity> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<UserJpaEntity> findByAppleSubject(String appleSubject);
}
