package com.seoulection.survey.infrastructure.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyAnswer;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;

/**
 * 설문 답(Postgres)의 <b>영속성 엔티티</b>. 순수 도메인 {@link SurveyAnswer}와 분리해 JPA/jsonb 매핑 관심사를
 * 이 클래스에 가둔다.
 *
 * <p>옛 {@code SurveyResponseJpaEntity}(사용자당 1행, {@code userId} 자연 PK)를 대체한다. 여기서는
 * 사용자당 문항 수만큼 행이 생기므로 자연 PK를 쓸 수 없어 대리 PK({@code id})를 두고,
 * {@code unique(user_id, question_key)}로 "문항당 최신 답 1개"를 강제한다. upsert는
 * {@link SurveyAnswerRepositoryImpl}이 기존 행을 찾아 같은 id로 교체하는 방식으로 수행한다
 * (Spring Data {@code save()}는 id가 있으면 merge/UPDATE, 없으면 INSERT).
 */
@Entity
@Table(name = "survey_answer",
        uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "question_key"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SurveyAnswerJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "question_key", nullable = false, length = 32)
    private String questionKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> codes;            // 빈 배열 허용

    @Column(name = "answered_at", nullable = false)
    private Instant answeredAt;

    private SurveyAnswerJpaEntity(Long id, Long userId, String questionKey,
                                  List<String> codes, Instant answeredAt) {
        this.id = id;
        this.userId = userId;
        this.questionKey = questionKey;
        this.codes = codes;
        this.answeredAt = answeredAt;
    }

    static SurveyAnswerJpaEntity insert(Long userId, SurveyAnswer answer) {
        return new SurveyAnswerJpaEntity(null, userId, answer.questionKey(),
                List.copyOf(answer.codes()), answer.answeredAt());
    }

    /** 기존 행의 id를 그대로 물려받아 답만 교체한다 — save()가 이걸 UPDATE로 처리한다. */
    SurveyAnswerJpaEntity replace(SurveyAnswer answer) {
        return new SurveyAnswerJpaEntity(id, userId, questionKey,
                List.copyOf(answer.codes()), answer.answeredAt());
    }

    String questionKey() {
        return questionKey;
    }

    SurveyAnswer toDomain() {
        return new SurveyAnswer(questionKey, codes, answeredAt);
    }
}
