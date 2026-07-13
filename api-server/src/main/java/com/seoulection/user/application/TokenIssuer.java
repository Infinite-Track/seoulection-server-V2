package com.seoulection.user.application;

import com.seoulection.user.domain.vo.TokenPair;

/**
 * 토큰 발급 <b>포트</b>. 구현(어댑터)은 {@code user.infrastructure.token}에 있다.
 *
 * <p>서명 알고리즘·클레임 구조 같은 기술 상세는 이 인터페이스 너머에 있다.
 * application은 "사용자에게 토큰 쌍을 발급한다"만 안다.
 */
public interface TokenIssuer {

    /** 액세스 + 리프레시 토큰을 함께 발급한다. 부분 발급은 없다. */
    TokenPair issue(Long userId);
}
