package com.seoulection.identity.auth.application.port.out;

import com.seoulection.identity.auth.domain.model.UserAccount;

import java.util.Optional;

/**
 * 사용자 저장소 — auth 가 <b>정의</b>하고 identity-core 가 <b>구현</b>한다(user.adapter.out.auth).
 *
 * <p>여기에는 자격증명·계정 수명에 필요한 연산만 둔다. 프로필(닉네임 등)은 core 가 직접 다룬다.
 */
public interface UserAccountPort {

    Optional<UserAccount> findById(Long id);

    Optional<UserAccount> findByEmail(String email);

    boolean existsByEmail(String email);

    /**
     * 신규 계정. 가입 시각·만 14세 확인 시각은 구현이 같은 값으로 찍는다({@code User.create}).
     *
     * @throws org.springframework.dao.DataIntegrityViolationException 사전검사~저장 사이 동시 가입으로 이메일 유일 제약이 뚫린 경우
     */
    UserAccount create(String email, String passwordHash, String nickname, int birthYear);

    /** {@code newPasswordHash} 는 이미 해시된 값이어야 한다. */
    void changePassword(Long id, String newPasswordHash);

    /** 회원 탈퇴. 구현은 soft-delete 다. */
    void delete(Long id);
}
