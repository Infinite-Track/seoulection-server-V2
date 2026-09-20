package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.domain.entity.SurveyQuestionTier;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 문항 마스터(Postgres)의 <b>영속성 엔티티</b>.
 *
 * <p>{@code questionKey}가 자연 PK다({@code @GeneratedValue} 없음) — 자연 키여야 어드민의 수정이 곧 upsert가 된다.
 */
@Entity
@Table(name = "survey_question")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SurveyQuestionJpaEntity {

    @Id
    @Column(name = "question_key", nullable = false, length = 32)
    private String questionKey;

    /** 영문/국문 병기 문구를 담을 수 있게 기본 255자보다 넉넉히 잡는다. */
    @Column(nullable = false, length = 512)
    private String title;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /**
     * soft delete 플래그. {@code columnDefinition}으로 기본값을 박아 두는 이유: {@code ddl-auto=update}가
     * 이미 행이 있는 테이블에 {@code NOT NULL} 컬럼을 추가하는 상황이라, 기본값 없이는 기존 행에서
     * ALTER TABLE이 실패한다({@code SurveyOptionJpaEntity.active}는 테이블이 비어 있을 때 추가돼 필요 없었다).
     */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active;

    /**
     * {@code active}와 같은 이유로 기본값을 박아 둔다 — 기존 행(AVOIDANCE, Q1~Q7)은 전부 CORE라
     * {@code default 'CORE'}가 정확한 값이다.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32, columnDefinition = "varchar(32) default 'CORE'")
    private SurveyQuestionTier tier;

    SurveyQuestion toDomain() {
        return new SurveyQuestion(questionKey, title, sortOrder, active, tier);
    }
}
