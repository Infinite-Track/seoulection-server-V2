package com.seoulection.product.admin.application.service;

import com.seoulection.product.admin.application.port.out.AdminProductRepository;
import com.seoulection.product.admin.domain.AdminProduct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

/**
 * 어드민의 제품 등록·수정.
 *
 * <p>🔴 사용자가 읽는 products_catalog(Postgres)에 쓰지 않는다. 그러면 검수도 끝나지 않은 제품이
 * 등록하는 순간 사용자에게 보인다.
 */
@Service
@RequiredArgsConstructor
public class AdminProductService {

    private final AdminProductRepository products;

    public AdminProduct create(String name, String nameKo, String brand, String category) {
        return products.save(new AdminProduct(UUID.randomUUID().toString(), name, nameKo, brand, category));
    }

    /** @return 그 id 의 제품이 없으면 비어 있다 — 없는 제품을 조용히 만들어 두지 않는다. */
    public Optional<AdminProduct> update(String id, String name, String nameKo, String brand, String category) {
        return products.findById(id)
                .map(found -> products.save(new AdminProduct(id, name, nameKo, brand, category)));
    }
}
