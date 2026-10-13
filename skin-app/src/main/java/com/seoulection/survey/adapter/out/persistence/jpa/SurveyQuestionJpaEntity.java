package com.seoulection.survey.adapter.out.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.domain.entity.SurveyQuestionRole;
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

    /**
     * 이 문항의 답이 들어가는 지표({@code skin_score_policy.feature_key}). V11에서 추가. 점수 없는 문항은 null.
     * FK는 마이그레이션이 건다 — 여기서 {@code @ManyToOne}으로 묶지 않는 이유는 survey와 skin 패키지가
     * 영속 엔티티 수준에서 서로 참조하지 않게 하기 위해서다.
     */
    @Column(name = "feature_key", length = 64)
    private String featureKey;

    /** 같은 지표 안의 비중(0~100). {@code active}와 같은 이유로 기본값을 박는다(기존 행이 있는 테이블에 NOT NULL 추가). */
    @Column(nullable = false, columnDefinition = "integer default 100")
    private int weight;

    /** 답을 점수에 어떻게 쓰나(CORE/MODIFIER/FLAG). 기본 CORE — 기존 점수 문항이 전부 CORE라 정확한 값이다. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16, columnDefinition = "varchar(16) default 'SCORE'")
    private SurveyQuestionRole role;

    SurveyQuestion toDomain() {
        return new SurveyQuestion(questionKey, title, sortOrder, active, tier,
                featureKey, weight, role == null ? SurveyQuestionRole.SCORE : role);
    }
}
