package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyResponse;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;

/**
 * 설문 응답(Postgres)의 <b>영속성 엔티티</b>. 순수 도메인 {@link SurveyResponse}과 분리해
 * JPA/jsonb 매핑 관심사를 이 클래스에 가둔다.
 *
 * <p><b>{@code userId}가 자연 PK다</b>({@code @GeneratedValue} 없음, 할당형). Spring Data {@code save()}는
 * id가 항상 non-null이라 merge 경로로 동작 → "사용자당 1행 교체(upsert)"가 성립한다. {@code Persistable}을
 * 구현해 이 기본 동작을 바꾸지 말 것.
 *
 * <p>답변 두 개는 jsonb 한 컬럼에 통째 저장한다(SQL 필터가 필요해지기 전까진 컬럼으로 펼치지 않음).
 * Hibernate가 클래스패스의 Jackson 3로 코드 리스트를 {@code ["PREGNANT",...]} 형태로 직렬화한다.
 *
 * <p>⚠️ 원소 타입이 enum에서 {@code String}(선택지 {@code code})으로 바뀌었지만 <b>jsonb 표현은 동일</b>하다
 * — 옛 enum 상수명을 그대로 code로 시드했기 때문. 그래서 기존 행은 마이그레이션 없이 그대로 읽힌다.
 * 대신 "모르는 값은 못 들어온다"는 보증이 타입에서 사라졌다 → {@code SurveyOptionCatalog}가 대신 막는다.
 */
@Entity
@Table(name = "survey_response")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SurveyResponseJpaEntity {

    @Id
    private Long userId;            // 자연 PK(users.id). 할당형 — save()가 곧 upsert.

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private List<String> avoidances;            // 빈 배열 허용

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private List<String> concerns;              // 빈 배열 허용

    @Column(nullable = false)
    private Instant submittedAt;

    private SurveyResponseJpaEntity(Long userId, List<String> avoidances,
                                    List<String> concerns, Instant submittedAt) {
        this.userId = userId;
        this.avoidances = avoidances;
        this.concerns = concerns;
        this.submittedAt = submittedAt;
    }

    static SurveyResponseJpaEntity fromDomain(SurveyResponse r) {
        // 도메인이 확정한 순서를 그대로 jsonb 배열 순서로 보존한다.
        return new SurveyResponseJpaEntity(r.userId(),
                List.copyOf(r.avoidances()), List.copyOf(r.concerns()), r.submittedAt());
    }

    SurveyResponse toDomain() {
        return SurveyResponse.of(userId, avoidances, concerns, submittedAt);
    }
}
