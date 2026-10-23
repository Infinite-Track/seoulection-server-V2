package com.seoulection.survey.application.port.out;

import com.seoulection.survey.domain.entity.SkinTypeRule;

import java.util.Optional;

/** 피부타입 계산 규칙(한 행) 저장소 포트. 어드민이 쓰고 skin-app 은 읽기만 한다. */
public interface SkinTypeRuleRepository {

    Optional<SkinTypeRule> find();
}
