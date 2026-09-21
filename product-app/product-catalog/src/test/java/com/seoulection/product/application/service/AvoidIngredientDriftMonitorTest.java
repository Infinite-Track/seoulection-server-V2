package com.seoulection.product.application.service;

import com.seoulection.product.application.port.out.AvoidIngredientRepository;
import com.seoulection.product.domain.vo.AvoidIngredientGroup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class AvoidIngredientDriftMonitorTest {

    @Mock
    AvoidIngredientRepository avoidIngredientRepository;

    @InjectMocks
    AvoidIngredientDriftMonitor monitor;

    @Test
    @DisplayName("그룹 목록에 없는 새 성분 이름을 그룹별로 찾아낸다")
    void findUnclassified() {
        given(avoidIngredientRepository.findDistinctInciNames()).willReturn(List.of(
                "dimethicone", "peg-8 dimethicone", "cetearyl alcohol", "t-butyl alcohol", "water"));

        assertThat(monitor.findUnclassified()).isEqualTo(Map.of(
                AvoidIngredientGroup.SILICONE, List.of("peg-8 dimethicone"),
                AvoidIngredientGroup.DRYING_ALCOHOL, List.of("t-butyl alcohol")
        ));
    }

    @Test
    @DisplayName("점검이 실패해도 기동을 막지 않는다")
    void run_swallowsFailure() {
        given(avoidIngredientRepository.findDistinctInciNames()).willThrow(new IllegalStateException("db down"));

        assertThatCode(() -> monitor.run(null)).doesNotThrowAnyException();
    }
}
