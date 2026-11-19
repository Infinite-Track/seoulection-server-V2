package com.seoulection.product.adapter.out.persistence.jpa;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    // 상품 목록 검색(기본·가격 오름·내림)은 켜진 조건만 넣은 동적 SQL 이다 — ProductCatalogSearchSql.
}
