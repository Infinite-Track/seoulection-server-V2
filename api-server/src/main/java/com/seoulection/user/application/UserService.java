package com.seoulection.user.application;

import com.seoulection.common.UnauthenticatedException;
import com.seoulection.user.application.dto.command.ChangePasswordCommand;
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

import java.time.Duration;
import java.util.UUID;

/**
 * 회원가입·로그인 유스케이스. 저장소는 도메인 포트({@link UserRepository})에만 의존한다.
 */
@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    /**
     * 회원가입. {@code guestUserId}가 있으면 <b>새 행을 만들지 않고 그 게스트 행을 승격</b>한다 —
     * PK가 유지되므로 게스트로 남긴 설문·피부 리포트가 그대로 계정의 것이 된다.
     */
    public UserResult signUp(SignUpCommand command) {
        // 1차: 친절한 사전검사(대부분의 중복은 여기서 걸린다).
        if (userRepository.existsByEmail(command.email())) {
            throw new AuthException(Reason.DUPLICATE_EMAIL, "중복 이메일(사전검사): " + command.email());
        }
        String hashedPassword = passwordEncoder.encode(command.password());
        User user = command.guestUserId() == null
                ? User.create(command.email(), hashedPassword, command.nickname(), command.birthYear())
                : promoteGuest(command.guestUserId(), command, hashedPassword);
        try {
            return UserResult.from(userRepository.save(user));
        } catch (DataIntegrityViolationException e) {
            // 2차: 사전검사~저장 사이 동시 가입으로 unique 제약이 뚫린 경우 → 같은 원인으로 통일(500 방지).
            throw new AuthException(Reason.DUPLICATE_EMAIL, "중복 이메일(unique 위반): " + command.email(), e);
        }
    }

    /**
     * 게스트로 방문한 <b>익명 행</b>에 계정 정보를 채워 넣는다.
     *
     * <p>승격 가능 여부의 판정은 도메인({@link User#promote})이 한다 — 여기서는 그 판정 실패를
     * 사용자에게 보일 수 있는 실패로 번역만 한다. {@code IllegalStateException}이 그대로 올라가면
     * 전역 핸들러가 500을 내는데, 이건 서버 잘못이 아니라 <b>못 쓰는 토큰으로 가입을 시도한 것</b>이다.
     */
    private User promoteGuest(Long guestUserId, SignUpCommand command, String hashedPassword) {
        User guest = userRepository.findById(guestUserId)
                // 토큰은 유효한데 행이 없다 = 게스트 정리 배치가 지웠거나 데이터가 어긋난 상태.
                .orElseThrow(() -> new UnauthenticatedException("로그인이 필요합니다."));
        try {
            return guest.promote(command.email(), hashedPassword, command.nickname(), command.birthYear());
        } catch (IllegalStateException e) {
            // 이미 승격된 행 = 옛 게스트 토큰의 재사용. 신규 가입으로 조용히 떨어뜨리면 안 된다 —
            // 그러면 "가입은 됐는데 게스트 때 만든 설문·리포트가 사라진" 상태를 사용자가 모른 채 지나간다.
            throw new AuthException(Reason.GUEST_ALREADY_PROMOTED,
                    "이미 승격된 게스트 행에 재승격 시도: guestUserId=" + guestUserId, e);
        }
    }

    /**
     * 광고 링크로 유입된 미가입 방문자의 {@code users} 행을 만든다.
     *
     * <p>비밀번호 자리에는 <b>어떤 평문과도 일치하지 않는 해시</b>를 넣는다. 랜덤 UUID를 인코딩하므로
     * 평문을 아는 사람이 아무도 없고, 따라서 이 행으로는 로그인이 성립하지 않는다(placeholder 이메일을
     * 알아낸 사람이 있어도 마찬가지다).
     */
    public UserResult createGuest(Duration guestTokenTtl) {
        String unusablePassword = passwordEncoder.encode(UUID.randomUUID().toString());
        return UserResult.from(userRepository.save(User.createGuest(unusablePassword, guestTokenTtl)));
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

    /** 내 정보 조회. */
    public UserResult findMe(Long userId) {
        return UserResult.from(require(userId));
    }

    /** 닉네임 변경. 이메일·비밀번호는 건드리지 않는다. */
    public UserResult updateNickname(Long userId, String nickname) {
        return UserResult.from(userRepository.save(require(userId).withNickname(nickname)));
    }

    /**
     * 비밀번호 변경 — <b>현재 비밀번호를 다시 확인한 뒤에만</b> 바꾼다.
     *
     * <p>토큰만으로 바꾸게 하면, 잠깐 자리를 비운 사이 열린 화면을 만진 사람이 계정을 통째로 빼앗는다.
     * 토큰은 "이 기기가 로그인돼 있다"는 증거일 뿐 "지금 본인이 앉아 있다"는 증거가 아니다.
     *
     * <p><b>기존 세션 무효화는 여기서 하지 않는다.</b> 이 서비스는 사용자 정보만 알고 토큰은 모른다 —
     * 세션을 끊는 일은 토큰을 아는 {@link AuthService}가 이 메서드를 호출한 뒤 이어서 한다.
     */
    public void changePassword(Long userId, ChangePasswordCommand command) {
        User user = require(userId);
        if (!passwordEncoder.matches(command.currentPassword(), user.password())) {
            // 로그인 실패(401)와 달리 이건 400이다 — 토큰은 멀쩡하고 요청 본문의 값이 틀린 것이다.
            throw new AuthException(Reason.INVALID_PASSWORD, "현재 비밀번호 불일치: userId=" + userId);
        }
        userRepository.save(user.withPassword(passwordEncoder.encode(command.newPassword())));
    }

    /**
     * 회원 탈퇴 — <b>현재 비밀번호를 재확인한 뒤에만</b> soft-delete 한다(changePassword와 같은 이유:
     * 잠깐 열어둔 화면 탈취 방지). soft-delete는 어댑터의 {@code @SQLDelete}가 처리하며,
     * 이후 {@code @SQLRestriction}으로 이 유저는 모든 조회에서 사라진다.
     *
     * <p><b>기존 세션 무효화는 여기서 하지 않는다.</b> 토큰을 아는 {@link AuthService}가 이 메서드 뒤에 이어서 한다.
     */
    public void withdraw(Long userId, String password) {
        User user = require(userId);
        if (!passwordEncoder.matches(password, user.password())) {
            throw new AuthException(Reason.INVALID_PASSWORD, "현재 비밀번호 불일치(탈퇴): userId=" + userId);
        }
        userRepository.delete(user);
    }

    /**
     * 토큰은 유효한데 사용자 행이 없다 = 탈퇴했거나 데이터가 어긋난 상태.
     * 이 토큰으로는 더 할 수 있는 게 없으므로 재로그인을 요구한다(401).
     */
    private User require(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UnauthenticatedException("로그인이 필요합니다."));
    }
}
