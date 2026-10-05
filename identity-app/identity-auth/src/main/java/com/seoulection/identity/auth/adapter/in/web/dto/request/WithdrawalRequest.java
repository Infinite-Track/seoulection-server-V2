package com.seoulection.identity.auth.adapter.in.web.dto.request;

/**
 * 회원 탈퇴 요청 본문 — <b>애플 계정만</b> 보낸다. 다른 계정은 본문 없이 부른다.
 *
 * @param appleAuthorizationCode 탈퇴 직전 애플 재인증으로 받은 authorization code(5분 안에 1회만 쓸 수 있다).
 */
public record WithdrawalRequest(String appleAuthorizationCode) {
}
