package com.seoulection.skin.domain.repository;

import com.seoulection.skin.domain.entity.SkinScorePolicy;

import java.util.List;

public interface SkinScorePolicyRepository {
    List<SkinScorePolicy> findAll();
}
