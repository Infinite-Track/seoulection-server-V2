package com.seoulection.product.application.service;

import com.seoulection.product.application.dto.AvoidIngredientGroupResult;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.application.port.out.AvoidIngredientRepository;
import com.seoulection.product.domain.vo.AvoidIngredientGroup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

@ExtendWith(MockitoExtension.class)
class AvoidIngredientServiceTest {

    @Mock
    AvoidIngredientRepository avoidIngredientRepository;

    @InjectMocks
    AvoidIngredientService avoidIngredientService;

    @Test
    @DisplayName("그룹은 성분 이름으로 펼치고 개별 성분은 소문자·trim·중복 제거해 하나의 집합으로 합친다")
    void resolve_mergesGroupsAndIngredients() {
        assertThat(avoidIngredientService.resolve(
                List.of("fragrance"),
                List.of(" Niacinamide ", "niacinamide", "1,2-Hexanediol", " ")
        ))
                .containsAll(AvoidIngredientGroup.FRAGRANCE.inciNames())
                .contains("niacinamide", "1,2-hexanediol")
                .hasSize(AvoidIngredientGroup.FRAGRANCE.inciNames().size() + 2);
    }

    @Test
    @DisplayName("선택이 없으면 빈 집합이다 — 필터를 걸지 않는다")
    void resolve_empty() {
        assertThat(avoidIngredientService.resolve(null, null)).isEmpty();
    }

    @Test
    @DisplayName("모르는 그룹 코드와 상한을 넘는 개별 성분은 거부한다")
    void resolve_rejectsInvalidInput() {
        assertThatThrownBy(() -> avoidIngredientService.resolve(List.of("ESSENTIAL_OIL"), null))
                .isInstanceOf(ProductException.class)
                .extracting(error -> ((ProductException) error).reason())
                .isEqualTo(ProductException.Reason.INVALID_PRODUCT_QUERY);

        List<String> tooMany = IntStream.rangeClosed(1, 21).mapToObj(i -> "ingredient-" + i).toList();
        assertThatThrownBy(() -> avoidIngredientService.resolve(null, tooMany))
                .isInstanceOf(ProductException.class);
    }

    @Test
    @DisplayName("설문 답은 그룹과 이름으로 고른 성분을 합치고, 그룹이 아닌 코드(NONE)는 건너뛴다")
    void resolveSurvey() {
        assertThat(avoidIngredientService.resolveSurvey(List.of("NONE"), List.of())).isEmpty();
        assertThat(avoidIngredientService.resolveSurvey(
                List.of("SILICONE", "NONE"), List.of("niacinamide")))
                .containsAll(AvoidIngredientGroup.SILICONE.inciNames())
                .contains("niacinamide")
                .hasSize(AvoidIngredientGroup.SILICONE.inciNames().size() + 1);
    }

    @Test
    @DisplayName("지금 상품에 걸리는 게 없는 그룹은 내려주지 않는다")
    void getGroups_hidesGroupsWithoutProducts() {
        given(avoidIngredientRepository.countProductsContainingAny(anyCollection())).willReturn(0L);
        given(avoidIngredientRepository.countProductsContainingAny(AvoidIngredientGroup.SILICONE.inciNames()))
                .willReturn(34L);

        assertThat(avoidIngredientService.getGroups())
                .extracting(AvoidIngredientGroupResult::code, AvoidIngredientGroupResult::productCount)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("SILICONE", 34L));
    }

    @Test
    @DisplayName("자동완성은 두 글자부터 조회한다")
    void suggest_requiresTwoCharacters() {
        given(avoidIngredientRepository.suggestInciNames("di", 10)).willReturn(List.of("dimethicone"));

        assertThat(avoidIngredientService.suggest(" D ")).isEmpty();
        assertThat(avoidIngredientService.suggest(null)).isEmpty();
        assertThat(avoidIngredientService.suggest(" Di ")).containsExactly("dimethicone");
        then(avoidIngredientRepository).should().suggestInciNames("di", 10);
        then(avoidIngredientRepository).shouldHaveNoMoreInteractions();
    }
}
