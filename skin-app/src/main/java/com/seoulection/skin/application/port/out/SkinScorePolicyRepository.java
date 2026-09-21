package com.seoulection.skin.application.port.out;

import com.seoulection.skin.domain.entity.SkinScorePolicy;

import java.util.List;

public interface SkinScorePolicyRepository {
    List<SkinScorePolicy> findAll();
}
