package com.seoulection.product.admin.adapter.out.persistence.mongo;

import org.springframework.data.mongodb.repository.MongoRepository;

/** 어드민 제품 문서 저장소. 쓰기 쪽(Write)의 유일한 저장소다. */
public interface AdminProductMongoRepository extends MongoRepository<AdminProductDocument, String> {
}
