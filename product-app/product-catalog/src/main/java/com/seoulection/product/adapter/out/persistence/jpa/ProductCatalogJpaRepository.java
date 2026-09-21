package com.seoulection.product.adapter.out.persistence.jpa;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductCatalogJpaRepository
        extends JpaRepository<ProductCatalogJpaEntity, String> {

    @Query("""
            select distinct c
            from ProductCatalogJpaEntity c
            left join fetch c.productUrls
            where c.id = :productId
            """)
    Optional<ProductCatalogJpaEntity> findDetailById(
            @Param("productId") String productId
    );

    /**
     * 홈의 "Trending" 섹션.
     *
     * <p>ACTIVE 트렌딩 정책이 있으면 그 정책으로 계산된 순위({@code product_trending.rank})를 그대로 쓴다 —
     * 정책에 들지 못한 상품은 나오지 않는다. 정책이 없으면(테이블이 비어 있으면) 예전 수식으로 폴백한다:
     * 언급 수(0.7)와 최신성(0.3, 30일 감쇠).
     *
     * <p>정책을 만들고 순위를 계산하는 쪽은 어드민이다(seoulection-admin 의 TrendingService 가 product-db 에 쓴다).
     * 여기서는 읽기만 한다. ACTIVE 정책은 동시에 하나뿐이다(V14 의 부분 유일 인덱스).
     *
     * <p>⚠️ V1 #57 의 쿼리는 폴백 수식에서 최신성 가중치({@code * 0.3})가 빠져 있다. 정책이 없을 때의 동작을
     * 바꾸지 않으려고 여기서는 원래 가중치를 유지했다.
     */
    @Query(value = """
            select catalog.*
            from products_catalog catalog
            join products_normalized normalized
              on normalized.product_id = catalog.id
            left join trending_policy policy
              on policy.status = 'ACTIVE'
            left join product_trending trending
              on trending.product_id = catalog.id
             and trending.policy_version = policy.version
            where policy.id is null or trending.id is not null
            order by
                case when policy.id is not null then trending.rank end asc nulls last,
                case when policy.id is null then
                    ln(1 + greatest(coalesce(catalog.mention_count, 0), 0)) * 0.7
                    + exp(
                        -greatest(
                            extract(epoch from (current_timestamp - normalized.summarized_at))
                            / 86400.0,
                            0
                        ) / 30.0
                    ) * 0.3
                end desc nulls last,
                normalized.summarized_at desc,
                catalog.id asc
            limit :limit
            """, nativeQuery = true)
    List<ProductCatalogJpaEntity> findTrending(@Param("limit") int limit);

    @Query(value = """
            select catalog.*
            from products_catalog catalog
            join products_normalized normalized
              on normalized.product_id = catalog.id
            order by (
                coalesce(normalized.allergen_risk, 0)
                + coalesce(normalized.pregnancy_risk, 0)
                + coalesce(normalized.comedogenicity_risk, 0)
                + coalesce(normalized.fragrance_risk, 0)
                + coalesce(normalized.irritancy_risk, 0)
                + coalesce(catalog.ad_ratio, 0)
            ) asc,
            normalized.summarized_at desc,
            catalog.id asc
            limit :limit
            """, nativeQuery = true)
    List<ProductCatalogJpaEntity> findCleanAndSafe(@Param("limit") int limit);

    @Query(value = """
            select catalog.*
            from products_catalog catalog
            join products_normalized normalized
              on normalized.product_id = catalog.id
            order by normalized.summarized_at desc, catalog.id asc
            limit :limit
            """, nativeQuery = true)
    List<ProductCatalogJpaEntity> findNewest(@Param("limit") int limit);

    @Query(value = """
            select catalog.*
            from products_catalog catalog
            join products_normalized normalized
              on normalized.product_id = catalog.id
            where lower(catalog.category) = 'sunscreen'
            order by normalized.summarized_at desc, catalog.id asc
            limit :limit
            """, nativeQuery = true)
    List<ProductCatalogJpaEntity> findLatestSunscreens(@Param("limit") int limit);

    /**
     * 기피 성분 필터({@code excludeIngredients})는 <b>쿼리 안에서</b> 건다. 받아온 뒤에 거르면 페이지마다 개수가
     * 들쭉날쭉해지고 커서가 가리키는 위치도 어긋난다. 아래 가격 정렬 두 쿼리도 같은 조건을 그대로 갖는다.
     *
     * <p>포함 성분({@code requireIngredients})은 "전부 들어 있어야 한다"다 — 고른 이름 중 이 상품에 든 것의
     * 가짓수가 고른 개수({@code requiredCount})와 같은지로 판정한다.
     *
     * <p>가격 범위({@code hasMinPrice}·{@code hasMaxPrice})도 세 쿼리가 같은 조건을 갖는다 — 정렬만 바꿨는데
     * 결과 구성이 달라지면 안 된다. 가격이 null 인 상품은 비교가 참이 아니라 범위를 걸면 빠진다.
     *
     * <p>{@code excludedInciNames}·{@code requiredInciNames}는 필터가 꺼져 있어도 비어 있으면 안 된다
     * ({@code in ()}은 문법 오류) — 호출부가 자리 채움 값을 넣어 보낸다.
     */
    @Query("""
            select c
            from ProductCatalogJpaEntity c
            where (:name = '' or lower(c.name) like lower(concat('%', :name, '%')))
            and (:brand = '' or lower(c.brand) like lower(concat('%', :brand, '%')))
            and (:category = '' or c.category = :category)
            and (:excludeIngredients = false or (
                exists (
                    select 1 from ProductIngredientJpaEntity known
                    where known.productId = c.id
                )
                and not exists (
                    select 1 from ProductIngredientJpaEntity avoided
                    where avoided.productId = c.id
                    and lower(trim(coalesce(avoided.inciName, avoided.rawName))) in :excludedInciNames
                )
            ))
            and (:requireIngredients = false or (
                select count(distinct lower(trim(coalesce(required.inciName, required.rawName))))
                from ProductIngredientJpaEntity required
                where required.productId = c.id
                and lower(trim(coalesce(required.inciName, required.rawName))) in :requiredInciNames
            ) = :requiredCount)
            and (:hasMinPrice = false or c.price >= :minPrice)
            and (:hasMaxPrice = false or c.price <= :maxPrice)
            and (:cursorProductId = '' or c.id > :cursorProductId)
            order by c.id asc
            """)
    List<ProductCatalogJpaEntity> search(
            @Param("name") String name,
            @Param("brand") String brand,
            @Param("category") String category,
            @Param("excludeIngredients") boolean excludeIngredients,
            @Param("excludedInciNames") Collection<String> excludedInciNames,
            @Param("requireIngredients") boolean requireIngredients,
            @Param("requiredInciNames") Collection<String> requiredInciNames,
            @Param("requiredCount") long requiredCount,
            @Param("hasMinPrice") boolean hasMinPrice,
            @Param("minPrice") BigDecimal minPrice,
            @Param("hasMaxPrice") boolean hasMaxPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("cursorProductId") String cursorProductId,
            Pageable pageable
    );

    /**
     * 가격 오름차순. 가격이 없는 상품은 {@code nullPriceKey}(아주 큰 값)로 치환돼 맨 뒤로 밀린다.
     *
     * <p>커서 조건이 정렬식과 <b>글자 그대로 같아야</b> 한다 — 한쪽만 coalesce를 빠뜨리면
     * 페이지 경계에서 상품이 사라지거나 중복된다. 그래서 정렬 키 치환값을 서비스가 한 곳
     * ({@code ProductCatalogSort.sortKeyOf})에서 만들어 여기로 넘긴다.
     *
     * <p>JPQL이 아니라 네이티브인 이유: 정렬식을 그대로 order by와 where 양쪽에 쓰려면
     * Pageable의 Sort로는 표현할 수 없다.
     */
    @Query(value = """
            select catalog.*
            from products_catalog catalog
            where (:name = '' or lower(catalog.name) like lower('%' || :name || '%'))
              and (:brand = '' or lower(catalog.brand) like lower('%' || :brand || '%'))
              and (:category = '' or catalog.category = :category)
              and (:excludeIngredients = false or (
                exists (
                  select 1 from product_ingredient known
                  where known.product_id = catalog.id
                )
                and not exists (
                  select 1 from product_ingredient avoided
                  where avoided.product_id = catalog.id
                    and lower(trim(coalesce(avoided.inci_name, avoided.raw_name))) in (:excludedInciNames)
                )
              ))
              and (:requireIngredients = false or (
                select count(distinct lower(trim(coalesce(required.inci_name, required.raw_name))))
                from product_ingredient required
                where required.product_id = catalog.id
                  and lower(trim(coalesce(required.inci_name, required.raw_name))) in (:requiredInciNames)
              ) = :requiredCount)
              and (:hasMinPrice = false or catalog.price >= cast(:minPrice as numeric))
              and (:hasMaxPrice = false or catalog.price <= cast(:maxPrice as numeric))
              and (
                :cursorProductId = ''
                or coalesce(catalog.price, cast(:nullPriceKey as numeric)) > cast(:cursorSortKey as numeric)
                or (
                  coalesce(catalog.price, cast(:nullPriceKey as numeric)) = cast(:cursorSortKey as numeric)
                  and catalog.id > :cursorProductId
                )
              )
            order by coalesce(catalog.price, cast(:nullPriceKey as numeric)) asc, catalog.id asc
            limit :limit
            """, nativeQuery = true)
    List<ProductCatalogJpaEntity> searchOrderByPriceAsc(
            @Param("name") String name,
            @Param("brand") String brand,
            @Param("category") String category,
            @Param("excludeIngredients") boolean excludeIngredients,
            @Param("excludedInciNames") Collection<String> excludedInciNames,
            @Param("requireIngredients") boolean requireIngredients,
            @Param("requiredInciNames") Collection<String> requiredInciNames,
            @Param("requiredCount") long requiredCount,
            @Param("hasMinPrice") boolean hasMinPrice,
            @Param("minPrice") BigDecimal minPrice,
            @Param("hasMaxPrice") boolean hasMaxPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("cursorSortKey") BigDecimal cursorSortKey,
            @Param("cursorProductId") String cursorProductId,
            @Param("nullPriceKey") BigDecimal nullPriceKey,
            @Param("limit") int limit
    );

    /** 가격 내림차순. 가격이 없는 상품은 {@code nullPriceKey}(아주 작은 값)로 치환돼 역시 맨 뒤로 간다. */
    @Query(value = """
            select catalog.*
            from products_catalog catalog
            where (:name = '' or lower(catalog.name) like lower('%' || :name || '%'))
              and (:brand = '' or lower(catalog.brand) like lower('%' || :brand || '%'))
              and (:category = '' or catalog.category = :category)
              and (:excludeIngredients = false or (
                exists (
                  select 1 from product_ingredient known
                  where known.product_id = catalog.id
                )
                and not exists (
                  select 1 from product_ingredient avoided
                  where avoided.product_id = catalog.id
                    and lower(trim(coalesce(avoided.inci_name, avoided.raw_name))) in (:excludedInciNames)
                )
              ))
              and (:requireIngredients = false or (
                select count(distinct lower(trim(coalesce(required.inci_name, required.raw_name))))
                from product_ingredient required
                where required.product_id = catalog.id
                  and lower(trim(coalesce(required.inci_name, required.raw_name))) in (:requiredInciNames)
              ) = :requiredCount)
              and (:hasMinPrice = false or catalog.price >= cast(:minPrice as numeric))
              and (:hasMaxPrice = false or catalog.price <= cast(:maxPrice as numeric))
              and (
                :cursorProductId = ''
                or coalesce(catalog.price, cast(:nullPriceKey as numeric)) < cast(:cursorSortKey as numeric)
                or (
                  coalesce(catalog.price, cast(:nullPriceKey as numeric)) = cast(:cursorSortKey as numeric)
                  and catalog.id > :cursorProductId
                )
              )
            order by coalesce(catalog.price, cast(:nullPriceKey as numeric)) desc, catalog.id asc
            limit :limit
            """, nativeQuery = true)
    List<ProductCatalogJpaEntity> searchOrderByPriceDesc(
            @Param("name") String name,
            @Param("brand") String brand,
            @Param("category") String category,
            @Param("excludeIngredients") boolean excludeIngredients,
            @Param("excludedInciNames") Collection<String> excludedInciNames,
            @Param("requireIngredients") boolean requireIngredients,
            @Param("requiredInciNames") Collection<String> requiredInciNames,
            @Param("requiredCount") long requiredCount,
            @Param("hasMinPrice") boolean hasMinPrice,
            @Param("minPrice") BigDecimal minPrice,
            @Param("hasMaxPrice") boolean hasMaxPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("cursorSortKey") BigDecimal cursorSortKey,
            @Param("cursorProductId") String cursorProductId,
            @Param("nullPriceKey") BigDecimal nullPriceKey,
            @Param("limit") int limit
    );
}
