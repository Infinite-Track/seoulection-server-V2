package com.seoulection.user.application.dto.result;

import com.seoulection.user.domain.vo.TokenPair;

/**
 * 로그인 유스케이스 결과 — 사용자 정보 + 발급된 토큰 쌍.
 * presentation의 응답 DTO가 이걸 웹 표현으로 옮긴다.
 */
public record LoginResult(UserResult user, TokenPair tokens) {
}
