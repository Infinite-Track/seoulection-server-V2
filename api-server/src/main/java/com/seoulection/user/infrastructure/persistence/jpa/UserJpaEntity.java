package com.seoulection.user.infrastructure.persistence.jpa;

import com.seoulection.user.domain.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;

/**
 * 사용자(Postgres)의 <b>영속성 엔티티</b>. 순수 도메인 {@link User}과 분리해 JPA 매핑을 가둔다.
 *
 * <p><b>회원 탈퇴는 soft-delete다</b>(영속 관심사라 도메인 {@link User}은 이를 모른다).
 * <ul>
 *   <li>{@code @SQLDelete} — {@code delete()}가 실제 삭제 대신 {@code deleted_at}에 시각을 찍는다.
 *   <li>{@code @SQLRestriction} — <b>모든 조회에 {@code deleted_at IS NULL}이 자동으로 붙는다.</b>
 *       그래서 탈퇴한 유저는 {@code findById}/{@code findByEmail}에서 안 보이고,
 *       {@code UserService.require()}가 그를 못 찾아 401로 떨어진다(별도 필터링 코드 불필요).
 * </ul>
 * ⚠️ Hibernate 7이라 {@code @Where}(deprecated)가 아니라 {@code @SQLRestriction}이다.
 *
 * <p>이메일 unique 제약은 탈퇴 후에도 그 행이 점유한다 → 같은 이메일 재가입은
 * {@code UserService.signUp}의 {@code DataIntegrityViolationException} 경로가 "중복 이메일"로 처리한다.
 */
@Entity
@Table(name = "users")
@SQLDelete(sql = "UPDATE users SET deleted_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class UserJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private String nickname;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant deletedAt;      // null = 활성, 값 있음 = 탈퇴 시각(@SQLDelete가 채운다)

    /**
     * 만 14세 이상 확인 시각. null = 이 항목이 생기기 전에 가입한 사용자.
     *
     * <p>⚠️ <b>nullable이어야 한다.</b> 이 앱은 {@code ddl-auto=update}라 컬럼이 자동 추가되는데,
     * {@code nullable = false}로 두면 기존 행들 때문에 {@code ALTER TABLE ... SET NOT NULL}이
     * 실패해 기동이 깨진다.
     */
    private Instant ageConfirmedAt;

    /**
     * 출생연도 자기신고(연령대 통계용). null = 이 항목이 생기기 전에 가입한 사용자.
     *
     * <p>⚠️ {@code ageConfirmedAt}과 <b>같은 이유로 nullable이어야 한다.</b> {@code ddl-auto=update}는
     * 기존 행을 채워 주지 않으므로 {@code nullable = false}면 {@code ALTER TABLE ... SET NOT NULL}이
     * 실패해 기동이 깨진다. "신규 가입은 필수"는 DB가 아니라 {@code SignUpRequest}/{@code SignUpCommand}가 막는다.
     */
    private Integer birthYear;

    /**
     * 게스트 토큰 만료 시각. <b>null = 정식 사용자</b>, 값 있음 = 아직 가입하지 않은 게스트.
     *
     * <p>⚠️ {@code ageConfirmedAt}과 <b>같은 이유로 nullable이어야 한다.</b> {@code ddl-auto=update}는
     * 기존 행을 채워 주지 않으므로 {@code nullable = false}면 기동 시 {@code ALTER TABLE} 이 실패한다.
     * 마침 의미도 일치한다 — 이 컬럼이 생기기 전에 가입한 사용자는 전부 정식 사용자(null)다.
     */
    private Instant guestExpiresAt;

    private UserJpaEntity(Long id, String email, String password, String nickname,
                          Instant createdAt, Instant ageConfirmedAt, Integer birthYear,
                          Instant guestExpiresAt) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.nickname = nickname;
        this.createdAt = createdAt;
        this.ageConfirmedAt = ageConfirmedAt;
        this.birthYear = birthYear;
        this.guestExpiresAt = guestExpiresAt;
    }

    static UserJpaEntity fromDomain(User u) {
        return new UserJpaEntity(u.id(), u.email(), u.password(), u.nickname(),
                u.createdAt(), u.ageConfirmedAt(), u.birthYear(), u.guestExpiresAt());
    }

    User toDomain() {
        return new User(id, email, password, nickname, createdAt, ageConfirmedAt, birthYear, guestExpiresAt);
    }
}
