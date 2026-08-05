package com.seoulection.common.security;

/**
 * 요청 주체의 <b>권한 등급</b>. 액세스 토큰의 {@code role} 클레임으로 실려 온다.
 *
 * <p><b>왜 {@code common.security}에 있나:</b> {@link AuthenticatedUser}와 같은 이유다.
 * 이 타입은 {@code SecurityConfig}(경로별 인가)와 필터가 쓰는 인증 관심사이지,
 * {@code user} 도메인의 개념이 아니다. {@code user}에 두면 인가 설정이 특정 도메인을 import하게 된다.
 *
 * <p><b>{@link #GUEST}는 "덜 인증된 사용자"가 아니라 "아직 가입하지 않은 사용자"다.</b>
 * 광고 링크로 유입돼 설문·피부 분석까지는 하되 계정은 없는 상태를 가리킨다. 이 등급의 주체도
 * {@code users} 행과 PK를 가지므로, 설문·리포트는 정식 사용자와 <b>똑같은 방식으로</b> 저장된다
 * (가입 시 그 행이 그대로 승격되므로 데이터 이관이 필요 없다).
 */
public enum UserRole {

    /** 가입을 마친 정식 사용자. 모든 보호 엔드포인트에 접근할 수 있다. */
    USER,

    /**
     * 미가입 방문자. 설문·피부 분석·추천까지만 허용된다.
     *
     * <p>허용 목록은 {@code SecurityConfig}에 <b>명시적으로</b> 적혀 있다. 기본값이
     * {@code hasRole("USER")}이므로, 새 엔드포인트가 실수로 게스트에게 열리는 일은 없다.
     */
    GUEST;

    /** Spring Security의 authority 표기(`ROLE_` 접두사 규약). {@code hasRole("USER")}가 이 형태를 요구한다. */
    public String authority() {
        return "ROLE_" + name();
    }
}
