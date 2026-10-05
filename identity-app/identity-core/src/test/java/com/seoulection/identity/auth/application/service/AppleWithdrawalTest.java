package com.seoulection.identity.auth.application.service;

import com.seoulection.configuration.security.AccessTokenBlacklist;
import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.configuration.security.TokenGenerationStore;
import com.seoulection.identity.auth.application.port.out.AppleAccountRevoker;
import com.seoulection.identity.auth.application.port.out.AppleIdentityVerifier;
import com.seoulection.identity.auth.application.port.out.RefreshTokenStore;
import com.seoulection.identity.auth.application.port.out.SocialIdTokenVerifier;
import com.seoulection.identity.auth.application.port.out.TokenIssuer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** 애플 계정 탈퇴의 순서 계약(V1 AppleWithdrawalTest 이식). */
class AppleWithdrawalTest {

    private final AccountService accounts = mock(AccountService.class);
    private final AppleAccountRevoker revoker = mock(AppleAccountRevoker.class);
    private final TokenGenerationStore generations = mock(TokenGenerationStore.class);
    private final AuthService auth = new AuthService(accounts, mock(TokenIssuer.class), mock(RefreshTokenStore.class),
            mock(AccessTokenBlacklist.class), generations, mock(SocialIdTokenVerifier.class),
            mock(AppleIdentityVerifier.class), revoker);

    private final AuthenticatedUser user = new AuthenticatedUser(1L, "jti", Instant.now().plusSeconds(60));

    @Test
    @DisplayName("★ 애플 토큰 폐기 → 탈퇴 → 세션 무효화 순서다")
    void revokesAppleBeforeDeletingAccount() {
        given(accounts.appleSubject(1L)).willReturn("apple-sub");

        auth.withdraw(user, "fresh-code");

        InOrder order = inOrder(revoker, accounts, generations);
        order.verify(revoker).revoke("fresh-code", "apple-sub");
        order.verify(accounts).withdraw(1L);
        order.verify(generations).invalidateAll(1L);
    }

    @Test
    @DisplayName("🔴 애플 폐기가 실패하면 계정을 지우지 않는다 — 지우고 나면 다시 시도할 방법이 없다")
    void failedRevocationKeepsAccount() {
        given(accounts.appleSubject(1L)).willReturn("apple-sub");
        willThrow(new IllegalArgumentException("Sign in with Apple again")).given(revoker).revoke(null, "apple-sub");

        assertThatThrownBy(() -> auth.withdraw(user)).isInstanceOf(IllegalArgumentException.class);

        verify(accounts, never()).withdraw(anyLong());
        verify(generations, never()).invalidateAll(anyLong());
    }

    @Test
    @DisplayName("애플 계정이 아니면 애플을 부르지 않는다 — 보낸 코드는 무시된다")
    void nonAppleAccountSkipsRevocation() {
        given(accounts.appleSubject(1L)).willReturn(null);

        auth.withdraw(user, "ignored-code");

        verify(revoker, never()).revoke(any(), any());
        verify(accounts).withdraw(1L);
        verify(generations).invalidateAll(1L);
    }
}
