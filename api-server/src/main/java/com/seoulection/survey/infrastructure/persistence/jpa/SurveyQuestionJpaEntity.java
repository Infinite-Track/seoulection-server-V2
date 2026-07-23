package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyQuestion;
import com.seoulection.survey.domain.enums.SurveyQuestionKey;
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
 * <p>{@code questionKey}가 자연 PK다({@code @GeneratedValue} 없음) — 문항은 코드 상수와 1:1이라
 * 대리 키를 둘 이유가 없고, 자연 키여야 어드민의 수정이 곧 upsert가 된다.
 */
@Entity
@Table(name = "survey_question")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SurveyQuestionJpaEntity {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "question_key", nullable = false, length = 32)
    private SurveyQuestionKey questionKey;

    @Column(nullable = false)
    private String title;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    SurveyQuestion toDomain() {
        return new SurveyQuestion(questionKey, title, sortOrder);
    }
}
