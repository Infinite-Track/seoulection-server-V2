package com.seoulection.user.application;

import com.seoulection.user.application.dto.command.LoginCommand;
import com.seoulection.user.application.dto.command.SignUpCommand;
import com.seoulection.user.application.dto.result.UserResult;
import com.seoulection.user.domain.entity.User;
import com.seoulection.user.domain.exception.AuthException;
import com.seoulection.user.domain.exception.AuthException.Reason;
import com.seoulection.user.domain.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 회원가입·로그인 유스케이스. 저장소는 도메인 포트({@link UserRepository})에만 의존한다.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserResult signUp(SignUpCommand command) {
        // 1차: 친절한 사전검사(대부분의 중복은 여기서 걸린다).
        if (userRepository.existsByEmail(command.email())) {
            throw new AuthException(Reason.DUPLICATE_EMAIL, "중복 이메일(사전검사): " + command.email());
        }
        User user = User.create(command.email(), passwordEncoder.encode(command.password()), command.nickname());
        try {
            return UserResult.from(userRepository.save(user));
        } catch (DataIntegrityViolationException e) {
            // 2차: 사전검사~저장 사이 동시 가입으로 unique 제약이 뚫린 경우 → 같은 원인으로 통일(500 방지).
            throw new AuthException(Reason.DUPLICATE_EMAIL, "중복 이메일(unique 위반): " + command.email(), e);
        }
    }

    public UserResult login(LoginCommand command) {
        // 이메일 없음/비번 불일치를 사용자에겐 구분해 알리지 않는다(계정 열거 방지). 구분은 로그 상세로만.
        User user = userRepository.findByEmail(command.email())
                .orElseThrow(() -> new AuthException(Reason.INVALID_CREDENTIALS, "이메일 없음: " + command.email()));
        if (!passwordEncoder.matches(command.password(), user.password())) {
            throw new AuthException(Reason.INVALID_CREDENTIALS, "비밀번호 불일치: " + command.email());
        }
        return UserResult.from(user);
    }
}
