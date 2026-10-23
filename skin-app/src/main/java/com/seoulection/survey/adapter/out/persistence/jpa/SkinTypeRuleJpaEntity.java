package com.seoulection.survey.adapter.out.persistence.jpa;

import com.seoulection.survey.domain.entity.SkinTypeRule;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** {@code survey_skin_type_rule} — 한 행(id = 1). 스키마는 V17. 어드민 저장소에 같은 매핑이 있다. */
@Entity
@Table(name = "survey_skin_type_rule")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SkinTypeRuleJpaEntity {

    @Id
    private Short id;

    @Column(name = "t_zone_question_key", nullable = false, length = 32)
    private String tZoneQuestionKey;

    @Column(name = "cheek_question_key", nullable = false, length = 32)
    private String cheekQuestionKey;

    @Column(name = "oily_max", nullable = false)
    private int oilyMax;

    @Column(name = "clear_min", nullable = false)
    private int clearMin;

    @Column(name = "dry_water_max", nullable = false)
    private int dryWaterMax;

    @Column(name = "prefer_self_declared", nullable = false, columnDefinition = "boolean default false")
    private boolean preferSelfDeclared;

    SkinTypeRule toDomain() {
        return new SkinTypeRule(tZoneQuestionKey, cheekQuestionKey, oilyMax, clearMin, dryWaterMax, preferSelfDeclared);
    }
}
