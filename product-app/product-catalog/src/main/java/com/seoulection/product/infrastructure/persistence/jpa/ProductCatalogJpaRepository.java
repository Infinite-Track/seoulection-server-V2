package com.seoulection.product.infrastructure.persistence.jpa;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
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

    @Query(value = """
            select catalog.*
            from products_catalog catalog
            join products_normalized normalized
              on normalized.product_id = catalog.id
            order by (
                ln(1 + greatest(coalesce(catalog.mention_count, 0), 0)) * 0.7
                + exp(
                    -greatest(
                        extract(epoch from (current_timestamp - normalized.summarized_at))
                        / 86400.0,
                        0
                    ) / 30.0
                ) * 0.3
            ) desc,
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

    @Query("""
            select c
            from ProductCatalogJpaEntity c
            where (:name = '' or lower(c.name) like lower(concat('%', :name, '%')))
            and (:brand = '' or lower(c.brand) like lower(concat('%', :brand, '%')))
            and (:category = '' or c.category = :category)
            and (:cursorProductId = '' or c.id > :cursorProductId)
            order by c.id asc
            """)
    List<ProductCatalogJpaEntity> search(
            @Param("name") String name,
            @Param("brand") String brand,
            @Param("category") String category,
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
            @Param("cursorSortKey") BigDecimal cursorSortKey,
            @Param("cursorProductId") String cursorProductId,
            @Param("nullPriceKey") BigDecimal nullPriceKey,
            @Param("limit") int limit
    );
}
