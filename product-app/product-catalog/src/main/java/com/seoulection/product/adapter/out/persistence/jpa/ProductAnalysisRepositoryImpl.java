package com.seoulection.product.adapter.out.persistence.jpa;

import com.seoulection.product.domain.entity.ProductAnalysis;
import com.seoulection.product.domain.entity.ProductInciIngredients;
import com.seoulection.product.application.port.out.ProductAnalysisRepository;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ProductAnalysisRepositoryImpl implements ProductAnalysisRepository {

    private final ProductIngredientJpaRepository ingredientRepository;
    private final ProductEfficacyJpaRepository efficacyRepository;

    @Override
    public ProductAnalysis findByProductId(ProductId productId) {
        var ingredientRows = ingredientRepository
                .findAllByProductIdOrderByInciOrderAscIdAsc(productId.value());
        var ingredients = new ProductInciIngredients(
                ingredientRows.stream().map(ProductIngredientJpaEntity::rawName).toList(),
                ingredientRows.stream().map(ProductIngredientJpaEntity::toDomain).toList()
        );
        var effects = efficacyRepository.findAllByProductIdOrderByIdAsc(productId.value()).stream()
                .map(ProductEfficacyJpaEntity::toEffect)
                .toList();
        return new ProductAnalysis(ingredients, effects);
    }
}
