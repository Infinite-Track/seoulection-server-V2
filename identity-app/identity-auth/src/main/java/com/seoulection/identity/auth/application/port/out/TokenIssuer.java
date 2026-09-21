package com.seoulection.identity.auth.application.port.out;

import com.seoulection.configuration.security.TokenGenerationStore;

import com.seoulection.identity.auth.domain.model.TokenPair;

/**
 * 토큰 발급 <b>포트</b>. 구현(어댑터)은 {@code user.infrastructure.token}에 있다.
 *
 * <p>서명 알고리즘·클레임 구조 같은 기술 상세는 이 인터페이스 너머에 있다.
 * application은 "사용자에게 토큰 쌍을 발급한다"만 안다.
 */
public interface TokenIssuer {

    /**
     * 액세스 + 리프레시 토큰을 함께 발급한다. 부분 발급은 없다.
     *
     * @param generation 이 토큰에 찍을 세대 번호({@link TokenGenerationStore}). 호출자가 읽어서 넘긴다 —
     *                   발급기가 직접 읽으면 액세스에 찍힌 세대와 리프레시에 저장된 세대가 서로 다른
     *                   시점의 값이 될 수 있다(그 사이 비밀번호가 바뀌면 둘이 어긋난다).
     */
    TokenPair issue(Long userId, long generation);
}
