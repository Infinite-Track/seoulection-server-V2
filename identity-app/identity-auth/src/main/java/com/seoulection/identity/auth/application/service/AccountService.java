package com.seoulection.identity.auth.application.service;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.auth.application.dto.command.ChangePasswordCommand;
import com.seoulection.identity.auth.application.dto.command.LoginCommand;
import com.seoulection.identity.auth.application.dto.command.SignUpCommand;
import com.seoulection.identity.auth.application.dto.command.SocialLoginCommand;
import com.seoulection.identity.auth.application.port.in.SignUpUseCase;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier;
import com.seoulection.identity.auth.application.port.out.UserAccountPort;
import com.seoulection.identity.auth.application.port.out.UserWithdrawalEvents;
import com.seoulection.identity.auth.application.dto.result.UserResult;
import com.seoulection.identity.auth.domain.model.UserAccount;
import com.seoulection.identity.auth.domain.exception.AuthException;
import com.seoulection.identity.auth.domain.exception.AuthException.Reason;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * 계정의 자격증명 — 가입·로그인·구글·비밀번호 변경·탈퇴. 저장소는 auth 가 정의한 {@link UserAccountPort} 로만 본다.
 *
 * <p>⚠️ 내 정보 조회·닉네임 변경은 여기 없다 — 토큰·자격증명과 무관해 identity-core(user)로 옮겼다(2026-09-17).
 * 토큰 발급·무효화는 {@link AuthService} 가 이 클래스를 부른 뒤 이어서 한다.
 */
@Service
@RequiredArgsConstructor
public class AccountService implements SignUpUseCase {

    private final UserAccountPort userAccounts;
    private final UserWithdrawalEvents withdrawalEvents;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    public UserResult signUp(SignUpCommand command) {
        // 1차: 친절한 사전검사(대부분의 중복은 여기서 걸린다).
        if (userAccounts.existsByEmail(command.email())) {
            throw new AuthException(Reason.DUPLICATE_EMAIL, "중복 이메일(사전검사): " + command.email());
        }
        try {
            return UserResult.from(userAccounts.create(command.email(),
                    passwordEncoder.encode(command.password()), command.nickname(), command.birthYear()));
        } catch (DataIntegrityViolationException e) {
            // 2차: 사전검사~저장 사이 동시 가입으로 unique 제약이 뚫린 경우 → 같은 원인으로 통일(500 방지).
            throw new AuthException(Reason.DUPLICATE_EMAIL, "중복 이메일(unique 위반): " + command.email(), e);
        }
    }

    /**
     * 소셜 로그인 — <b>가입과 로그인이 한 경로다.</b> 이미 있으면 그 계정을 돌려주고, 없으면 만든다.
     *
     * <h2>🔴 이메일이 확인된 경우에만 기존 계정과 연결한다</h2>
     * 구글이 {@code email_verified=true}로 보증했다면 그 사람은 <b>실제로 그 메일함을 통제한다</b> —
     * 비밀번호 재설정으로도 계정을 가져갈 수 있는 사람이므로 연결해도 새 공격면이 아니다.
     * 반대로 확인되지 않은 이메일로 연결을 허용하면, 남의 주소를 적어 둔 계정 하나로
     * <b>그 이메일의 기존 계정을 통째로 가져갈 수 있다.</b>
     *
     * <p>소셜로 새로 만든 계정에는 <b>어떤 평문과도 일치하지 않는 해시</b>를 넣는다. 랜덤 UUID를 인코딩하므로
     * 평문을 아는 사람이 아무도 없고, 따라서 이 계정으로는 비밀번호 로그인이 성립하지 않는다.
     * 별도 컬럼 없이 "소셜 전용 계정"이 자연히 강제된다.
     */
    public UserResult socialLogin(SocialIdTokenVerifier.SocialAccount account,
                                  SocialLoginCommand command) {
        Optional<UserAccount> existing = userAccounts.findByEmail(account.email());
        if (existing.isPresent()) {
            if (!account.emailVerified()) {
                throw new AuthException(Reason.INVALID_CREDENTIALS,
                        "이메일 미확인 소셜 계정으로 기존 계정 연결 시도: " + account.email());
            }
            // 🔴 애플 계정은 애플 sub 로만 들어온다. 같은 이메일의 구글 토큰으로 애플 계정에 들어가게 두면
            //    "이메일이 같으면 같은 사람"을 애플 쪽에서는 보증한 적이 없는데 연결해 주는 셈이다.
            if (existing.get().isAppleAccount()) {
                throw new AuthException(Reason.INVALID_CREDENTIALS,
                        "구글 토큰으로 애플 계정 연결 시도: " + account.email());
            }
            return UserResult.from(existing.get());
        }

        // ── 여기부터는 신규 가입이다. 가입 정보(만 14세 확인·출생연도)가 있어야 진행할 수 있다.
        // 🔴 이 검사가 <b>기존 계정 조회 뒤</b>에 있는 것이 핵심이다. 앞에 두면 재방문자도 걸려서
        //    매 로그인마다 출생연도를 다시 묻게 된다(그게 이 변경 이전의 동작이었다).
        if (!command.hasSignUpInfo()) {
            throw new AuthException(Reason.SIGNUP_INFO_REQUIRED,
                    "신규 소셜 계정인데 가입 정보 없음: " + account.email());
        }

        String unusablePassword = passwordEncoder.encode(UUID.randomUUID().toString());
        String nickname = (account.name() == null || account.name().isBlank())
                ? "Member" : account.name();
        try {
            return UserResult.from(userAccounts.create(
                    account.email(), unusablePassword, nickname, command.birthYear()));
        } catch (DataIntegrityViolationException e) {
            // 조회~저장 사이에 같은 이메일이 생긴 경우(동시 요청). 500 대신 같은 원인으로 통일한다.
            throw new AuthException(Reason.DUPLICATE_EMAIL, "중복 이메일(unique 위반): " + account.email(), e);
        }
    }

    /**
     * 애플 로그인 — 구글과 달리 <b>이메일이 아니라 애플 {@code sub} 로</b> 계정을 찾고, 이메일로 기존 계정에 연결하지 않는다.
     *
     * <p>애플은 이메일을 숨김 릴레이({@code ...@privaterelay.appleid.com})로 주거나 재로그인 때 아예 주지 않는다.
     * 그래서 재방문자는 이메일 없이도 {@code sub} 만으로 들어와야 하고, 이미 같은 이메일의 계정이 있으면
     * 합치지 않고 409({@code DUPLICATE_EMAIL})로 기존 로그인 수단을 쓰게 한다(V1 #46 과 같은 정책).
     */
    public UserResult appleLogin(SocialIdTokenVerifier.SocialAccount account, SocialLoginCommand command) {
        Optional<UserAccount> existing = userAccounts.findByAppleSubject(account.providerId());
        if (existing.isPresent()) {
            return UserResult.from(existing.get());
        }
        if (!command.hasSignUpInfo()) {
            throw new AuthException(Reason.SIGNUP_INFO_REQUIRED, "신규 애플 계정인데 가입 정보 없음: sub=" + account.providerId());
        }
        if (account.email() == null || account.email().isBlank() || !account.emailVerified()) {
            throw new UnauthenticatedException("Please sign in with Apple again and share an email address.");
        }
        if (userAccounts.existsByEmail(account.email())) {
            throw new AuthException(Reason.DUPLICATE_EMAIL, "애플 가입 이메일이 기존 계정과 겹침: " + account.email());
        }
        try {
            return UserResult.from(userAccounts.createApple(account.email(),
                    passwordEncoder.encode(UUID.randomUUID().toString()), "Member", command.birthYear(),
                    account.providerId()));
        } catch (DataIntegrityViolationException e) {
            // 같은 이메일 또는 같은 애플 sub 의 동시 가입. 500 대신 같은 원인으로 통일한다.
            throw new AuthException(Reason.DUPLICATE_EMAIL, "애플 동시 가입(unique 위반): sub=" + account.providerId(), e);
        }
    }

    /** 이 계정의 애플 {@code sub}. 애플 계정이 아니면 {@code null}. */
    public String appleSubject(Long userId) {
        return require(userId).appleSubject();
    }

    public UserResult login(LoginCommand command) {
        // 이메일 없음/비번 불일치를 사용자에겐 구분해 알리지 않는다(계정 열거 방지). 구분은 로그 상세로만.
        UserAccount user = userAccounts.findByEmail(command.email())
                .orElseThrow(() -> new AuthException(Reason.INVALID_CREDENTIALS, "이메일 없음: " + command.email()));
        if (!passwordEncoder.matches(command.password(), user.passwordHash())) {
            throw new AuthException(Reason.INVALID_CREDENTIALS, "비밀번호 불일치: " + command.email());
        }
        return UserResult.from(user);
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
        UserAccount user = require(userId);
        if (!passwordEncoder.matches(command.currentPassword(), user.passwordHash())) {
            // 로그인 실패(401)와 달리 이건 400이다 — 토큰은 멀쩡하고 요청 본문의 값이 틀린 것이다.
            throw new AuthException(Reason.INVALID_PASSWORD, "현재 비밀번호 불일치: userId=" + userId);
        }
        userAccounts.changePassword(user.id(), passwordEncoder.encode(command.newPassword()));
    }

    /**
     * Google 전용 회원 탈퇴 — 인증된 현재 사용자를 soft-delete 한다. Google 가입자는 서비스에서
     * 입력할 비밀번호가 없으므로 액세스 토큰의 사용자 식별만 사용한다. soft-delete는 어댑터의
     * {@code @SQLDelete}가 처리하며, 이후 {@code @SQLRestriction}으로 이 유저는 모든 조회에서 사라진다.
     *
     * <p>🔴 soft-delete 와 탈퇴 이벤트 기록은 <b>한 트랜잭션</b>이다 — 둘 중 하나만 남으면 다른 서비스에
     * 개인정보가 영영 남거나(이벤트 유실), 탈퇴하지 않은 사용자의 데이터가 지워진다(이벤트만 커밋).
     *
     * <p><b>기존 세션 무효화는 여기서 하지 않는다.</b> 토큰을 아는 {@link AuthService}가 이 메서드 뒤에 이어서 한다.
     */
    @Transactional
    public void withdraw(Long userId) {
        Long id = require(userId).id();
        userAccounts.delete(id);
        withdrawalEvents.recordWithdrawn(id, Instant.now());
    }

    /**
     * 토큰은 유효한데 사용자 행이 없다 = 탈퇴했거나 데이터가 어긋난 상태.
     * 이 토큰으로는 더 할 수 있는 게 없으므로 재로그인을 요구한다(401).
     */
    private UserAccount require(Long userId) {
        return userAccounts.findById(userId)
                .orElseThrow(() -> new UnauthenticatedException("Please sign in to continue."));
    }
}
