package com.seoulection.user.domain.entity;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * 사용자 — <b>순수 도메인 엔티티</b>(영속 기술 무의존).
 *
 * <p>JPA 매핑은 {@code infrastructure.persistence.jpa.UserJpaEntity}가 담당한다.
 * {@code password}는 이미 해시된 값이며, 해싱/검증은 application(UserService)이 한다.
 *
 * @param id             저장 전에는 {@code null}(영속 시 부여). 신규 생성은 {@link #create}.
 * @param email          로그인 아이디(유니크).
 * @param password       BCrypt 해시된 비밀번호.
 * @param nickname       표시 이름.
 * @param createdAt      가입 시각.
 * @param ageConfirmedAt 만 14세 이상임을 확인받은 시각. <b>{@code null}이면 "확인 기록 없음"</b> —
 *                       이 항목이 생기기 전에 가입한 사용자다. "만 14세 미만"이라는 뜻이 <b>아니다</b>
 *                       (미확인 상태로는 가입 자체가 되지 않으므로 그런 사용자는 존재하지 않는다).
 * @param birthYear      출생연도 자기신고. <b>{@code null}이면 "이 항목이 생기기 전에 가입한 사용자"</b>다
 *                       ({@code ageConfirmedAt}과 같은 이유 — {@code ddl-auto=update}라 기존 행을
 *                       채울 수 없다). 신규 가입은 {@code SignUpCommand}가 필수로 막는다.
 *                       <p>월·일을 받지 않는 것은 의도다 — 용도가 연령대 통계라 연도면 충분하고,
 *                       개인정보는 목적에 필요한 최소한만 수집한다.
 * @param guestExpiresAt <b>{@code null}이면 정식 사용자</b>, 값이 있으면 아직 가입하지 않은 게스트다
 *                       (값은 게스트 토큰이 만료되는 시각 = 이후로는 이 행을 계정에 붙일 방법이 없다).
 *                       <p>boolean이 아니라 시각인 이유는 {@code ageConfirmedAt}과 같다 — 그리고
 *                       덤으로 <b>승격되지 않은 게스트 행을 정리하는 배치의 기준</b>이 공짜로 생긴다.
 */
public record User(
        Long id,
        String email,
        String password,
        String nickname,
        Instant createdAt,
        Instant ageConfirmedAt,
        Integer birthYear,
        Instant guestExpiresAt
) {

    /** 게스트 행의 이메일 도메인. 실제로 메일이 가지 않는 예약 도메인이라 정상 가입과 절대 충돌하지 않는다. */
    private static final String GUEST_EMAIL_DOMAIN = "@guest.local";

    private static final String GUEST_NICKNAME = "게스트";

    /**
     * 아직 저장되지 않은 신규 사용자(id 미부여). {@code hashedPassword}는 해시된 값이어야 한다.
     *
     * <p>동의 시각을 인자로 받지 않고 가입 시각과 같은 값으로 찍는다 — 신규 가입은 동의 없이는
     * 성립하지 않으므로({@code SignUpCommand}가 막는다) 두 시각이 갈릴 여지가 없다.
     * 나중에 "약관 개정 후 재동의" 같은 흐름이 생기면 그때 {@code withAgeConfirmedAt}를 따로 만든다.
     *
     * <p>{@code birthYear}는 primitive {@code int}로 받는다 — 신규 가입에 출생연도가 없는 경우는
     * 없으므로(커맨드가 막는다) 여기서 null을 허용할 이유가 없다. 필드가 {@code Integer}인 것은
     * 오직 <b>기존 행</b>을 표현하기 위해서다.
     */
    public static User create(String email, String hashedPassword, String nickname, int birthYear) {
        Instant now = Instant.now();
        return new User(null, email, hashedPassword, nickname, now, now, birthYear, null);
    }

    /**
     * 아직 가입하지 않은 방문자(광고 링크 유입)를 위한 {@code users} 행.
     *
     * <p><b>왜 굳이 행을 만드나:</b> 설문·피부 리포트의 {@code userId}는 not null이다. 게스트에게도
     * 진짜 PK를 주면 저장 경로·소유권 검사·추천 서버 계약을 <b>하나도 바꾸지 않고</b> 그대로 쓸 수 있고,
     * 가입은 이 행을 {@link #promote}하는 것으로 끝나 <b>데이터 이관 자체가 없어진다.</b>
     *
     * <p>{@code email}·{@code nickname}이 placeholder인 이유: 실제 값을 받을 수 없는데 컬럼은
     * {@code nullable = false}다. 그 컬럼들을 nullable로 푸는 대신 placeholder를 택했다 —
     * "이메일 없는 사용자"라는 상태를 도메인에 들이면 그걸 다루는 분기가 코드 전체로 번진다.
     *
     * <p>{@code ageConfirmedAt}·{@code birthYear}는 {@code null}이다 — <b>게스트에게는 아직 아무것도
     * 확인받지 않았다.</b> 만 14세 확인은 가입 시점에 이뤄진다.
     *
     * @param unusableHashedPassword 어떤 평문과도 일치하지 않는 해시. 게스트 행으로는 로그인이
     *                               성립하지 않아야 한다(비밀번호를 아는 사람이 아무도 없어야 한다).
     * @param ttl                    게스트 토큰의 수명. 이 시각이 지나면 승격시킬 방법이 없다.
     */
    public static User createGuest(String unusableHashedPassword, Duration ttl) {
        Instant now = Instant.now();
        String placeholderEmail = "guest-" + UUID.randomUUID() + GUEST_EMAIL_DOMAIN;
        return new User(null, placeholderEmail, unusableHashedPassword, GUEST_NICKNAME,
                now, null, null, now.plus(ttl));
    }

    /** 아직 가입하지 않은 방문자인가. */
    public boolean isGuest() {
        return guestExpiresAt != null;
    }

    /**
     * 게스트 행을 정식 계정으로 <b>승격</b>한다 — 같은 {@code id}를 유지하므로 이 사용자가 게스트로 남긴
     * 설문·피부 리포트가 <b>그대로 계정의 것이 된다</b>(옮기는 코드가 필요 없다).
     *
     * <p>{@code createdAt}은 <b>게스트로 처음 들어온 시각을 유지</b>한다. 광고 유입 시점이 이 사용자와의
     * 첫 접점이라, 가입 시각으로 덮으면 유입~가입 사이 구간이 사라진다.
     *
     * @throws IllegalStateException 이미 정식 사용자인 행에 호출한 경우. <b>이 검사가 계정 탈취를 막는
     *         마지막 방벽이다</b> — 승격 직후에도 옛 게스트 토큰은 만료 전까지 살아 있어서, 그걸로 가입을
     *         한 번 더 부르면 방금 만든 계정의 이메일·비밀번호를 덮어쓸 수 있다.
     */
    public User promote(String email, String hashedPassword, String nickname, int birthYear) {
        if (!isGuest()) {
            throw new IllegalStateException("이미 정식 사용자인 계정은 승격할 수 없습니다. userId=" + id);
        }
        return new User(id, email, hashedPassword, nickname, createdAt, Instant.now(), birthYear, null);
    }

    /** 닉네임만 바꾼 새 값. record라 원본은 그대로 두고 사본을 만든다(setter 없음). */
    public User withNickname(String newNickname) {
        return new User(id, email, password, newNickname, createdAt, ageConfirmedAt, birthYear, guestExpiresAt);
    }

    /** 비밀번호만 바꾼 새 값. {@code newHashedPassword}는 <b>이미 해시된</b> 값이어야 한다. */
    public User withPassword(String newHashedPassword) {
        return new User(id, email, newHashedPassword, nickname, createdAt, ageConfirmedAt, birthYear, guestExpiresAt);
    }
}
