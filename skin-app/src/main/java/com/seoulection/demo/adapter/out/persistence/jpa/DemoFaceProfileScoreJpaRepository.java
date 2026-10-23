package com.seoulection.demo.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemoFaceProfileScoreJpaRepository
        extends JpaRepository<DemoFaceProfileScoreJpaEntity, DemoFaceProfileScoreJpaEntity.Key> {

    List<DemoFaceProfileScoreJpaEntity> findByCodeIn(List<String> codes);
}
