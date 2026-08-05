package com.seoulection.user.application;

import com.seoulection.user.domain.vo.IssuedToken;
import com.seoulection.user.domain.vo.TokenPair;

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

    /**
     * 게스트에게는 <b>액세스 토큰만</b> 발급한다 — 리프레시가 없다.
     *
     * <p>리프레시는 "이 사람이 계속 로그인 상태여야 한다"는 약속이고, 게스트에게 줄 약속이 아니다.
     * 광고 유입 흐름(설문 → 촬영 → 결과)은 한 자리에서 끝나므로 액세스 토큰 수명이면 충분하다.
     *
     * <p>대가는 분명하다: <b>만료되면 갱신할 방법이 없다.</b> 도중에 이탈했다 돌아온 방문자는 새 게스트가 되고,
     * 이전 설문·리포트는 주인 없이 남는다(무해하지만 회수 불가).
     */
    IssuedToken issueGuestAccessToken(Long guestUserId, long generation);
}
