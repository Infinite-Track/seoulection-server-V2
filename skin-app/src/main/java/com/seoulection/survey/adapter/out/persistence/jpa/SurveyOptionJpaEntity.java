package com.seoulection.survey.adapter.out.persistence.jpa;

import com.seoulection.survey.domain.entity.SurveyOption;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
 * 컬럼을 바꿀 땐 어드민의 대응 엔티티도 같이 고쳐야 한다. {@code value} 컬럼도 마찬가지다 —
 * 어드민이 이 필드를 보고 고치게 하려면 어드민 저장소에도 매핑을 추가해야 한다(이 저장소 밖의 일).
 */
@Entity
@Table(name = "survey_option",
        uniqueConstraints = @UniqueConstraint(columnNames = {"question_key", "code"}))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SurveyOptionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_key", nullable = false, length = 32)
    private String questionKey;

    /** 저장·API 계약 키. 생성 후 불변(어드민이 수정 못 하게 막는다). */
    @Column(nullable = false, length = 64)
    private String code;

    /** 영문/국문 병기 라벨을 담을 수 있게 기본 255자보다 넉넉히 잡는다. */
    @Column(nullable = false, length = 512)
    private String label;

    /**
     * 이 선택지의 점수(0~100). 카테고리성 선택지(회피 항목, 무응답 등)는 null.
     * 사용자에게는 절대 노출하지 않는다 — {@code SurveyQuestionsResult.Option}이 이 필드를 담지 않는다.
     */
    @Column
    private Integer value;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean exclusive;

    /** soft delete 플래그. false면 신규 제출에서 선택 불가. */
    @Column(nullable = false)
    private boolean active;

    /** 이 선택지를 고르면 문항이 속한 지표 점수의 상한(0~100). V11에서 추가. 규칙 없는 보통 선택지는 null. */
    @Column(name = "caps_feature_at")
    private Integer capsFeatureAt;

    /** 이 선택지를 고르면 피부과 진료 안내를 띄운다. V11에서 추가 — 기존 행이 있어 기본값을 박는다. */
    @Column(name = "refer_dermatologist", nullable = false, columnDefinition = "boolean default false")
    private boolean referDermatologist;

    SurveyOption toDomain() {
        return new SurveyOption(id, questionKey, code, label, value, sortOrder, exclusive, active,
                capsFeatureAt, referDermatologist);
    }
}
