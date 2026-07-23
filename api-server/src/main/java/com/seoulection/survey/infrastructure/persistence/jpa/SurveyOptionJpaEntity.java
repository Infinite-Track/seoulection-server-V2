package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyOption;
import com.seoulection.survey.domain.enums.SurveyQuestionKey;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 선택지 마스터(Postgres)의 <b>영속성 엔티티</b>. 순수 도메인 {@link SurveyOption}과 분리해 JPA 매핑을 가둔다.
 *
 * <p>⚠️ <b>이 테이블은 api-server와 seoulection-admin이 함께 쓴다.</b> 스키마의 주인은 api-server다
 * ({@code ddl-auto=update}로 여기 매핑이 곧 DDL). 어드민 쪽은 {@code ddl-auto=none}으로 붙으므로,
 * 컬럼을 바꿀 땐 어드민의 대응 엔티티도 같이 고쳐야 한다.
 *
 * <p>{@code @Enumerated(STRING)}이다 — ORDINAL로 두면 enum 순서가 바뀔 때 기존 행의 의미가 조용히 뒤집힌다.
 */
@Entity
@Table(name = "survey_option",
        uniqueConstraints = @UniqueConstraint(columnNames = {"question_key", "code"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SurveyOptionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_key", nullable = false, length = 32)
    private SurveyQuestionKey questionKey;

    /** 저장·API 계약 키. 생성 후 불변(어드민이 수정 못 하게 막는다). */
    @Column(nullable = false, length = 64)
    private String code;

    @Column(nullable = false)
    private String label;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean exclusive;

    /** soft delete 플래그. false면 신규 제출에서 선택 불가. */
    @Column(nullable = false)
    private boolean active;

    SurveyOption toDomain() {
        return new SurveyOption(id, questionKey, code, label, sortOrder, exclusive, active);
    }
}
