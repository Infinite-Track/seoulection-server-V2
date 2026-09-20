package com.seoulection.identity.auth.domain.model;

import java.time.Instant;

/**
 * 발급된 토큰 하나 — <b>순수 도메인 값</b>(기술 무의존).
 *
 * <p>토큰 문자열과 만료 시각을 <b>함께</b> 들고 다닌다. 만료 시각은 응답에 실어야 하는데,
 * 토큰 문자열에서 다시 파싱해 꺼내는 것은 낭비이자 계층 위반(도메인이 JWT 포맷을 알게 된다)이다.
 * 발급한 쪽이 이미 아는 값이므로 그대로 들고 나온다.
 *
 * @param value     클라이언트에 나가는 토큰 문자열
 * @param expiresAt 만료 시각
 */
public record IssuedToken(String value, Instant expiresAt) {
}
