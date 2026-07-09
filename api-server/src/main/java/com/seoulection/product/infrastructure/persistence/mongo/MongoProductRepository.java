package com.seoulection.product.infrastructure.persistence.mongo;

import com.seoulection.product.domain.entity.Product;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.domain.repository.ProductRepository;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class MongoProductRepository implements ProductRepository {

    private final MongoTemplate mongoTemplate;

    @Value("${product.mongodb.collection:products_normalized}")
    private String productsCollection;

    @Override
    public Optional<Product> findById(ProductId productId) {
        ObjectId objectId;
        try {
            objectId = new ObjectId(productId.value());
        } catch (IllegalArgumentException e) {
            throw new ProductException(
                    ProductException.Reason.INVALID_PRODUCT_ID,
                    "Mongo ObjectId 변환 실패 productId=" + productId.value(),
                    e
            );
        }

        Document product = mongoTemplate.findOne(
                Query.query(Criteria.where("_id").is(objectId)),
                Document.class,
                productsCollection
        );

        return Optional.ofNullable(product).map(this::toProduct);
    }

    private Product toProduct(Document product) {
        return new Product(
                product.getObjectId("_id").toHexString(),
                product.getString("product_name"),
                product.getString("brand"),
                product.getString("category"),
                number(product, "water"),
                number(product, "oily_intensity"),
                number(product, "pores"),
                number(product, "blackhead"),
                number(product, "acne"),
                number(product, "wrinkle"),
                number(product, "dark_circle"),
                number(product, "sensitivity"),
                number(product, "melanin"),
                number(product, "rough"),
                number(product, "red_spot"),
                number(product, "allergen_risk"),
                number(product, "comedogenicity_risk"),
                number(product, "fragrance_risk"),
                number(product, "irritancy_risk"),
                number(product, "pregnancy_risk"),
                number(product, "skin_type_dry"),
                number(product, "skin_type_oily"),
                number(product, "skin_type_combination"),
                number(product, "skin_type_normal"),
                product.getString("summarized_at")
        );
    }

    private double number(Document product, String key) {
        Object value = product.get(key);
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return 0.0;
    }
}
