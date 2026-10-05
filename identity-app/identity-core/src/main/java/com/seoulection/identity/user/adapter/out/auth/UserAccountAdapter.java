package com.seoulection.identity.user.adapter.out.auth;

import com.seoulection.identity.auth.application.port.out.UserAccountPort;
import com.seoulection.identity.auth.domain.model.UserAccount;
import com.seoulection.identity.user.application.port.out.UserRepository;
import com.seoulection.identity.user.domain.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * identity-auth 가 정의한 {@link UserAccountPort} 의 구현 — auth 가 사용자 데이터를 읽고 쓰는 유일한 통로.
 *
 * <p>🔴 방향: core → auth. auth 는 {@code User} 도 이 클래스도 모른다. 변환({@code User} ↔ {@link UserAccount})은 여기서만 한다.
 */
@Component
@RequiredArgsConstructor
public class UserAccountAdapter implements UserAccountPort {

    private final UserRepository userRepository;

    @Override
    public Optional<UserAccount> findById(Long id) {
        return userRepository.findById(id).map(UserAccountAdapter::toAccount);
    }

    @Override
    public Optional<UserAccount> findByEmail(String email) {
        return userRepository.findByEmail(email).map(UserAccountAdapter::toAccount);
    }

    @Override
    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(email);
    }

    @Override
    public Optional<UserAccount> findByAppleSubject(String appleSubject) {
        return userRepository.findByAppleSubject(appleSubject).map(UserAccountAdapter::toAccount);
    }

    /** ⚠️ 유일 제약 위반({@code DataIntegrityViolationException})은 감싸지 않고 그대로 올린다 — auth 가 409 로 바꾼다. */
    @Override
    public UserAccount create(String email, String passwordHash, String nickname, int birthYear) {
        return toAccount(userRepository.save(User.create(email, passwordHash, nickname, birthYear)));
    }

    @Override
    public UserAccount createApple(String email, String passwordHash, String nickname, int birthYear,
                                   String appleSubject) {
        return toAccount(userRepository.save(
                User.createApple(email, passwordHash, nickname, birthYear, appleSubject)));
    }

    @Override
    public void changePassword(Long id, String newPasswordHash) {
        userRepository.findById(id)
                .ifPresent(user -> userRepository.save(user.withPassword(newPasswordHash)));
    }

    @Override
    public void delete(Long id) {
        userRepository.findById(id).ifPresent(userRepository::delete);
    }

    private static UserAccount toAccount(User user) {
        return new UserAccount(user.id(), user.email(), user.password(), user.nickname(), user.birthYear(),
                user.appleSubject());
    }
}
