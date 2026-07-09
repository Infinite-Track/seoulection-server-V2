package com.seoulection.product.domain.repository;

import com.seoulection.product.domain.entity.Product;
import com.seoulection.product.domain.vo.ProductId;

import java.util.Optional;

public interface ProductRepository {

    Optional<Product> findById(ProductId productId);
}
