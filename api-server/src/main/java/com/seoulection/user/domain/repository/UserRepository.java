package com.seoulection.user.domain.repository;

import com.seoulection.user.domain.entity.User;

import java.util.Optional;

/**
 * 사용자 저장소 <b>포트</b>(도메인이 정의하는 계약). JPA 같은 기술은 여기 없다.
 * 구현(어댑터)은 {@code infrastructure.persistence.jpa.UserRepositoryImpl}.
 */
public interface UserRepository {

    User save(User user);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
