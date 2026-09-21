package com.seoulection.product.application.service;

import com.seoulection.product.application.port.out.AvoidIngredientRepository;
import com.seoulection.product.domain.vo.AvoidIngredientGroup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 기피 성분 그룹 목록이 낡는 것을 잡는다.
 *
 * <p>그룹 필터는 확정된 이름과의 완전 일치라, 신제품이 목록에 없는 이름(예: 새 실리콘 유도체)을 들고 오면
 * 그 상품은 조용히 필터를 통과한다. 기동할 때마다 상품 성분을 훑어, 그룹의 후보 패턴에는 걸리는데 아직
 * 그룹에도 "아님" 목록에도 없는 이름을 경고로 남긴다. 경고가 뜨면 {@link AvoidIngredientGroup}의 둘 중
 * 한쪽에 그 이름을 넣으면 된다.
 *
 * <p>감시가 실패해도 기동은 계속한다 — 이건 점검이지 서비스 조건이 아니다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AvoidIngredientDriftMonitor implements ApplicationRunner {

    private final AvoidIngredientRepository avoidIngredientRepository;

    @Override
    public void run(ApplicationArguments args) {
        try {
            findUnclassified().forEach((group, names) -> log.warn(
                    "기피 성분 그룹에 분류되지 않은 성분 이름이 있다 group={} names={}", group, names));
        } catch (RuntimeException e) {
            log.warn("기피 성분 그룹 점검 실패", e);
        }
    }

    Map<AvoidIngredientGroup, List<String>> findUnclassified() {
        List<String> inciNames = avoidIngredientRepository.findDistinctInciNames();

        Map<AvoidIngredientGroup, List<String>> unclassified = new LinkedHashMap<>();
        Arrays.stream(AvoidIngredientGroup.values()).forEach(group -> {
            List<String> names = inciNames.stream()
                    .filter(name -> name != null && group.isUnclassified(name))
                    .sorted()
                    .toList();
            if (!names.isEmpty()) {
                unclassified.put(group, names);
            }
        });
        return unclassified;
    }
}
