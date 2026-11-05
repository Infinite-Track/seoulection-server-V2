package com.seoulection.product.application.service;

import com.seoulection.product.application.dto.AvoidIngredientGroupResult;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.application.port.out.AvoidIngredientRepository;
import com.seoulection.product.domain.vo.AvoidIngredientGroup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 기피 성분 선택을 상품 필터가 쓰는 INCI 이름 집합으로 바꾼다.
 *
 * <p>선택은 두 갈래로 들어온다 — 그룹 코드({@link AvoidIngredientGroup})와 자동완성에서 고른 개별 성분 이름.
 * 둘을 하나의 이름 집합으로 합쳐 넘기므로, 목록 쿼리와 recommendation-server는 그룹이 있다는 것을 모른다.
 */
@Service
@RequiredArgsConstructor
// ⚠️ 클래스 레벨에 @Transactional 을 두지 말 것 — resolve·resolveRequired·resolveSurvey 는 DB 를 쓰지 않는데,
//    readOnly 트랜잭션이 열리면 그때마다 커넥션을 빌려 읽기 전용 설정·커밋을 왕복한다(상품 목록 1건에 빈 트랜잭션 2번).
//    DB 를 읽는 getGroups·suggest 에만 붙인다.
public class AvoidIngredientService {

    /** 자동완성은 두 글자부터 — 한 글자는 거의 모든 성분에 걸려 후보로서 의미가 없다. */
    private static final int MIN_QUERY_LENGTH = 2;
    private static final int SUGGESTION_LIMIT = 10;
    /** 개별 성분 상한. 쿼리의 in 절이 끝없이 커지는 것과, 결과가 0건이 되도록 쌓는 것을 막는다. */
    private static final int MAX_INGREDIENTS = 20;
    private static final int MAX_INGREDIENT_NAME_LENGTH = 300;

    private final AvoidIngredientRepository avoidIngredientRepository;

    /** 지금 상품에 하나도 걸리지 않는 그룹은 뺀다 — 눌러도 목록이 변하지 않는 선택지는 고장으로 읽힌다. */
    @Transactional(readOnly = true)
    public List<AvoidIngredientGroupResult> getGroups() {
        return Arrays.stream(AvoidIngredientGroup.values())
                .map(group -> AvoidIngredientGroupResult.of(
                        group,
                        avoidIngredientRepository.countProductsContainingAny(group.inciNames())
                ))
                .filter(group -> group.productCount() > 0)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<String> suggest(String query) {
        String normalized = normalize(query);
        if (normalized.length() < MIN_QUERY_LENGTH) {
            return List.of();
        }
        return avoidIngredientRepository.suggestInciNames(normalized, SUGGESTION_LIMIT);
    }

    /** 요청 파라미터에서 온 선택 — 모르는 그룹 코드는 조용히 무시하지 않고 400으로 거부한다. */
    public Set<String> resolve(Collection<String> groupCodes, Collection<String> ingredientNames) {
        Set<String> excluded = new LinkedHashSet<>();

        for (String code : nullToEmpty(groupCodes)) {
            AvoidIngredientGroup group = AvoidIngredientGroup.fromCode(code)
                    .orElseThrow(() -> new ProductException(
                            ProductException.Reason.INVALID_PRODUCT_QUERY,
                            "모르는 기피 성분 그룹 code=" + code
                    ));
            excluded.addAll(group.inciNames());
        }

        List<String> names = nullToEmpty(ingredientNames).stream()
                .map(this::normalize)
                .filter(name -> !name.isEmpty())
                .distinct()
                .toList();
        if (names.size() > MAX_INGREDIENTS) {
            throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_QUERY,
                    "기피 성분 개수 초과 count=" + names.size()
            );
        }
        for (String name : names) {
            if (name.length() > MAX_INGREDIENT_NAME_LENGTH) {
                throw new ProductException(
                        ProductException.Reason.INVALID_PRODUCT_QUERY,
                        "기피 성분 이름 길이 초과 length=" + name.length()
                );
            }
            excluded.add(name);
        }

        return excluded;
    }

    /** 포함 성분 — 자동완성에서 고른 이름만 온다(그룹 개념이 없다). 모양과 상한은 기피 성분과 같다. */
    public Set<String> resolveRequired(Collection<String> ingredientNames) {
        return resolve(List.of(), ingredientNames);
    }

    /**
     * 저장된 설문 답에서 온 선택(성분 그룹 + 이름으로 고른 성분) — recommendation-app 이 추천 후보를 요청할 때 그대로 실어 보낸다.
     * 설문의 주인은 skin-app 이고 여기서는 값만 받는다(V1 은 한 프로세스라 SurveyDerivedInput 을 직접 받았다).
     *
     * <p>관리자가 그룹에 대응하지 않는 선택지(예: NONE)를 둘 수 있으므로 <b>모르는 코드는 건너뛴다</b> — 여기서 던지면
     * 이미 저장된 답 때문에 추천 전체가 막힌다. 요청 파라미터에서 온 선택({@link #resolve})이 400 으로 거부하는 것과 다르다.
     * 이름은 설문 제출 때 이미 같은 모양(소문자·trim)으로 정규화돼 저장되지만, 서비스 경계를 넘어온 값이라 한 번 더 맞춘다.
     */
    public Set<String> resolveSurvey(Collection<String> groupCodes, Collection<String> ingredientNames) {
        Set<String> excluded = new LinkedHashSet<>();
        for (String code : nullToEmpty(groupCodes)) {
            AvoidIngredientGroup.fromCode(code).ifPresent(group -> excluded.addAll(group.inciNames()));
        }
        nullToEmpty(ingredientNames).stream()
                .map(this::normalize)
                .filter(name -> !name.isEmpty() && name.length() <= MAX_INGREDIENT_NAME_LENGTH)
                .limit(MAX_INGREDIENTS)
                .forEach(excluded::add);
        return excluded;
    }

    private String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private <T> Collection<T> nullToEmpty(Collection<T> values) {
        return values == null ? List.of() : values;
    }
}
