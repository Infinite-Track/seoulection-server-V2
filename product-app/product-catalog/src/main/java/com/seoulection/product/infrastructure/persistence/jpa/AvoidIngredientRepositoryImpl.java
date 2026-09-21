package com.seoulection.product.infrastructure.persistence.jpa;

import com.seoulection.product.domain.repository.AvoidIngredientRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

/**
 * 성분 이름은 {@code inci_name}(INCI 분석이 표준화한 이름)을 쓰고, 분석 전이라 비어 있으면 {@code raw_name}으로
 * 대신한다. 상품 목록의 기피 성분 필터({@link ProductCatalogJpaRepository})와 <b>같은 식</b>이어야 한다 —
 * 자동완성에서 고른 이름이 필터에서 그대로 일치해야 하기 때문이다.
 */
@Repository
@RequiredArgsConstructor
public class AvoidIngredientRepositoryImpl implements AvoidIngredientRepository {

    private static final String INCI_NAME = "lower(trim(coalesce(ingredient.inci_name, ingredient.raw_name)))";

    private final NamedParameterJdbcTemplate jdbcTemplate;

    @Override
    public List<String> suggestInciNames(String query, int limit) {
        // 앞에서부터 맞는 이름을 먼저 보여준다 — "dimeth"에는 "vinyl dimethicone"보다 "dimethicone"이 먼저다.
        return jdbcTemplate.queryForList("""
                        select name from (
                            select distinct %s as name
                            from product_ingredient ingredient
                        ) names
                        where name like :contains escape '\\'
                        order by case when name like :startsWith escape '\\' then 0 else 1 end, length(name), name
                        limit :limit
                        """.formatted(INCI_NAME),
                new MapSqlParameterSource()
                        .addValue("contains", "%" + escapeLike(query) + "%")
                        .addValue("startsWith", escapeLike(query) + "%")
                        .addValue("limit", limit),
                String.class);
    }

    @Override
    public long countProductsContainingAny(Collection<String> inciNames) {
        if (inciNames.isEmpty()) {
            return 0;
        }
        Long count = jdbcTemplate.queryForObject("""
                        select count(distinct ingredient.product_id)
                        from product_ingredient ingredient
                        where %s in (:names)
                        """.formatted(INCI_NAME),
                new MapSqlParameterSource("names", inciNames),
                Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public List<String> findDistinctInciNames() {
        return jdbcTemplate.queryForList("""
                        select distinct %s
                        from product_ingredient ingredient
                        """.formatted(INCI_NAME),
                new MapSqlParameterSource(),
                String.class);
    }

    /** 사용자가 친 {@code %}, {@code _}가 와일드카드로 먹지 않게 한다. */
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
