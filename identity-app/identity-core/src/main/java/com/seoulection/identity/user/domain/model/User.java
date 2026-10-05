package com.seoulection.identity.user.domain.model;

import java.time.Instant;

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
 * @param appleSubject   애플 계정의 {@code sub}(안정 식별자). {@code null} 이면 애플로 만든 계정이 아니다.
 *                       애플 계정은 이메일이 아니라 <b>이 값으로</b> 찾는다 — 애플은 이메일을 숨김 릴레이로 주거나 재로그인 때 아예 안 준다.
 */
public record User(
        Long id,
        String email,
        String password,
        String nickname,
        Instant createdAt,
        Instant ageConfirmedAt,
        Integer birthYear,
        String appleSubject
) {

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

    /** 애플로 가입한 신규 사용자. 그 밖은 {@link #create} 와 같다. */
    public static User createApple(String email, String hashedPassword, String nickname, int birthYear,
                                   String appleSubject) {
        Instant now = Instant.now();
        return new User(null, email, hashedPassword, nickname, now, now, birthYear, appleSubject);
    }

    public boolean isAppleAccount() {
        return appleSubject != null;
    }

    /** 닉네임만 바꾼 새 값. record라 원본은 그대로 두고 사본을 만든다(setter 없음). */
    public User withNickname(String newNickname) {
        return new User(id, email, password, newNickname, createdAt, ageConfirmedAt, birthYear, appleSubject);
    }

    /** 비밀번호만 바꾼 새 값. {@code newHashedPassword}는 <b>이미 해시된</b> 값이어야 한다. */
    public User withPassword(String newHashedPassword) {
        return new User(id, email, newHashedPassword, nickname, createdAt, ageConfirmedAt, birthYear, appleSubject);
    }
}
