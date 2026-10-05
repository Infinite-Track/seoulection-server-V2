package com.seoulection.identity.user.application.port.out;

import com.seoulection.identity.user.domain.model.User;

import java.util.Optional;

/**
 * 사용자 저장소 <b>포트</b>(도메인이 정의하는 계약). JPA 같은 기술은 여기 없다.
 * 구현(어댑터)은 {@code infrastructure.persistence.jpa.UserRepositoryImpl}.
 */
public interface UserRepository {

    User save(User user);

    /** 토큰의 subject(사용자 PK)로 찾는다. 내 정보 조회·수정은 이메일이 아니라 이걸로 시작한다. */
    Optional<User> findById(Long id);

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** 애플 계정은 이메일이 아니라 애플 {@code sub} 로 찾는다. */
    Optional<User> findByAppleSubject(String appleSubject);

    /** 회원 탈퇴. 구현은 soft-delete다(어댑터의 @SQLDelete가 deleted_at을 찍는다). */
    void delete(User user);
}
