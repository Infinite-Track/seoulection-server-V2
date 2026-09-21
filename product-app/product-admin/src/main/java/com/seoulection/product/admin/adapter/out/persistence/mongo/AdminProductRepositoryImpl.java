package com.seoulection.product.admin.adapter.out.persistence.mongo;

import com.seoulection.product.admin.application.port.out.AdminProductRepository;
import com.seoulection.product.admin.domain.AdminProduct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class AdminProductRepositoryImpl implements AdminProductRepository {

    private final AdminProductMongoRepository products;

    /**
     * 같은 id 로 저장하면 문서를 통째로 덮어쓴다(부분 갱신이 아니다).
     *
     * <p>문서에 담긴 것이 이 다섯 필드와 {@code updated_at} 뿐이라 덮어써도 잃는 값이 없다.
     * 필드가 늘면 이 메서드부터 먼저 깨져야 한다 — 그래서 생성자로 새로 만든다.
     */
    @Override
    public AdminProduct save(AdminProduct product) {
        return toDomain(products.save(new AdminProductDocument(
                product.id(), product.name(), product.nameKo(), product.brand(), product.category())));
    }

    @Override
    public Optional<AdminProduct> findById(String id) {
        return products.findById(id).map(AdminProductRepositoryImpl::toDomain);
    }

    private static AdminProduct toDomain(AdminProductDocument document) {
        return new AdminProduct(document.getId(), document.getName(), document.getNameKo(),
                document.getBrand(), document.getCategory());
    }
}
