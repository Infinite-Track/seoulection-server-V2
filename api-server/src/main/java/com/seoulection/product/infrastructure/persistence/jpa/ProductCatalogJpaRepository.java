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
