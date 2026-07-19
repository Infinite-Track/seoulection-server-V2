package com.seoulection.product.infrastructure.persistence.jpa;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductCatalogJpaRepository
        extends JpaRepository<ProductCatalogJpaEntity, String> {

    @Query("""
            select c
            from ProductCatalogJpaEntity c
            left join fetch c.productUrl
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
}
