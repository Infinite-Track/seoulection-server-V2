package com.seoulection.demo.adapter.out.persistence.jpa;

import com.seoulection.demo.application.port.out.DemoFaceProfileRepository;
import com.seoulection.demo.domain.entity.DemoFaceProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
@RequiredArgsConstructor
public class DemoFaceProfileRepositoryImpl implements DemoFaceProfileRepository {

    private final DemoFaceProfileJpaRepository profiles;
    private final DemoFaceProfileScoreJpaRepository scores;

    @Override
    public List<DemoFaceProfile> findActiveOrdered() {
        return withScores(profiles.findByActiveTrueOrderBySortOrderAscCodeAsc());
    }

    @Override
    public List<DemoFaceProfile> findActiveByCodes(List<String> codes) {
        if (codes.isEmpty()) {
            return List.of();
        }
        return withScores(profiles.findByActiveTrueAndCodeInOrderBySortOrderAscCodeAsc(codes));
    }

    /** 점수는 한 번에 읽는다(얼굴마다 쿼리하면 얼굴 수만큼 늘어난다). */
    private List<DemoFaceProfile> withScores(List<DemoFaceProfileJpaEntity> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<String, Map<String, Double>> scoresByCode = new HashMap<>();
        scores.findByCodeIn(rows.stream().map(DemoFaceProfileJpaEntity::code).toList())
                .forEach(s -> scoresByCode.computeIfAbsent(s.code(), c -> new HashMap<>()).put(s.featureKey(), s.score()));
        return rows.stream()
                .map(r -> new DemoFaceProfile(r.code(), r.label(), r.imageUrl(), r.sortOrder(), r.active(),
                        Map.copyOf(scoresByCode.getOrDefault(r.code(), Map.of()))))
                .toList();
    }
}
