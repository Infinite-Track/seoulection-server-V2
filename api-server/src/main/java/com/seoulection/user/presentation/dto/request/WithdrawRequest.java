package com.seoulection.user.presentation.dto.request;

import jakarta.validation.constraints.NotBlank;

/**
 * 회원 탈퇴 요청.
 *
 * <p>{@code password}를 다시 받는다 — 토큰만으로 지우게 하면 잠깐 열어둔 화면을 만진 사람이
 * 계정을 통째로 없앨 수 있다(changePassword와 같은 이유). 탈퇴는 그보다 더 파괴적이다.
 */
public record WithdrawRequest(
        @NotBlank(message = "Please enter your password.")
        String password
) {
}
