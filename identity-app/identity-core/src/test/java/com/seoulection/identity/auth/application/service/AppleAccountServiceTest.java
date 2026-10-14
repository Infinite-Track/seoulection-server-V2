package com.seoulection.identity.auth.application.service;

import com.seoulection.configuration.security.UnauthenticatedException;
import com.seoulection.identity.auth.application.dto.command.SocialLoginCommand;
import com.seoulection.identity.auth.application.dto.result.UserResult;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier.SocialAccount;
import com.seoulection.identity.auth.application.port.out.UserAccountPort;
import com.seoulection.identity.auth.application.port.out.UserWithdrawalEvents;
import com.seoulection.identity.auth.domain.exception.AuthException;
import com.seoulection.identity.auth.domain.exception.AuthException.Reason;
import com.seoulection.identity.auth.domain.model.UserAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** 애플 계정의 조회·가입 정책(V1 AppleLoginTest 이식). 저장소는 포트라 모킹한다. */
class AppleAccountServiceTest {

    private final UserAccountPort userAccounts = mock(UserAccountPort.class);
    private final AccountService service = new AccountService(userAccounts, mock(UserWithdrawalEvents.class));

    private static final SocialLoginCommand NO_SIGNUP_INFO = new SocialLoginCommand("token", null, null);
    private static final SocialLoginCommand WITH_SIGNUP_INFO = new SocialLoginCommand("token", true, 2000);

    @Test
    @DisplayName("재방문자는 이메일이 없어도 애플 sub 로 들어온다 — 이메일로 찾지 않는다")
    void returningAccountUsesSubjectEvenWithoutEmail() {
        given(userAccounts.findByAppleSubject("sub")).willReturn(Optional.of(appleAccount("relay@example.com", "sub")));

        UserResult result = service.appleLogin(apple("sub", null, false), NO_SIGNUP_INFO);

        assertThat(result.appleAccount()).isTrue();
        verify(userAccounts, never()).findByEmail(any());
    }

    @Test
    @DisplayName("신규인데 가입 정보가 없으면 SIGNUP_INFO_REQUIRED — 저장하지 않는다")
    void newAccountRequiresSignupInfo() {
        assertThatThrownBy(() -> service.appleLogin(apple("sub", "new@example.com", true), NO_SIGNUP_INFO))
                .isInstanceOf(AuthException.class)
                .extracting(e -> ((AuthException) e).reason()).isEqualTo(Reason.SIGNUP_INFO_REQUIRED);
        verify(userAccounts, never()).createApple(any(), any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("🔴 같은 이메일의 기존 계정과 합치지 않는다 — 409 로 기존 로그인 수단을 쓰게 한다")
    void doesNotMergeIntoExistingEmail() {
        given(userAccounts.existsByEmail("same@example.com")).willReturn(true);

        assertThatThrownBy(() -> service.appleLogin(apple("sub", "same@example.com", true), WITH_SIGNUP_INFO))
                .isInstanceOf(AuthException.class)
                .extracting(e -> ((AuthException) e).reason()).isEqualTo(Reason.DUPLICATE_EMAIL);
        verify(userAccounts, never()).createApple(any(), any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("신규 가입인데 이메일을 안 주면(공유 거부) 다시 로그인하게 한다")
    void newAccountWithoutEmailIsRejected() {
        assertThatThrownBy(() -> service.appleLogin(apple("sub", null, false), WITH_SIGNUP_INFO))
                .isInstanceOf(UnauthenticatedException.class);
    }

    @Test
    @DisplayName("신규 가입은 애플 sub 를 함께 저장한다")
    void newAccountStoresSubject() {
        given(userAccounts.createApple(eq("new@example.com"), anyString(), eq("Member"), eq(2000), eq("sub")))
                .willReturn(appleAccount("new@example.com", "sub"));

        assertThat(service.appleLogin(apple("sub", "new@example.com", true), WITH_SIGNUP_INFO).appleAccount()).isTrue();
    }

    @Test
    @DisplayName("🔴 구글 토큰으로 같은 이메일의 애플 계정에 들어갈 수 없다")
    void googleCannotEnterAppleAccountThroughMatchingEmail() {
        given(userAccounts.findByEmail("same@example.com")).willReturn(Optional.of(appleAccount("same@example.com", "sub")));

        assertThatThrownBy(() -> service.socialLogin(
                new SocialAccount("google", "google-sub", "same@example.com", true, null), NO_SIGNUP_INFO))
                .isInstanceOf(AuthException.class)
                .extracting(e -> ((AuthException) e).reason()).isEqualTo(Reason.INVALID_CREDENTIALS);
    }

    private static SocialAccount apple(String sub, String email, boolean emailVerified) {
        return new SocialAccount("apple", sub, email, emailVerified, null);
    }

    private static UserAccount appleAccount(String email, String sub) {
        return new UserAccount(1L, email, "hash", "Member", 2000, sub);
    }
}
