package com.seoulection.product.admin.adapter.out.persistence.mongo;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;

import java.time.Instant;

/**
 * 어드민이 고치는 제품 — <b>MongoDB</b>.
 *
 * <p>🔴 사용자가 읽는 {@code products_catalog}(Postgres)에 어드민이 직접 쓰지 않는다.
 * 이 시스템에서는 <b>저장소가 곧 단계</b>다 — Mongo 에 있으면 검수 중, Postgres 에 있으면 공개.
 * 어드민이 Postgres 에 바로 쓰면 검수도 끝나지 않은 제품이 그 순간 사용자에게 보인다.
 *
 * <p>컬렉션 이름은 seoulection-admin 이 쓰는 것과 같다({@code products}) — 같은 문서를
 * 두 앱이 보는 것이지 복제본이 아니다.
 */
@Document(collection = "products")
public class AdminProductDocument {

    @Id
    private String id;

    private String name;

    @Field("name_kr")
    private String nameKo;

    private String brand;
    private String category;

    @Field("updated_at")
    private Instant updatedAt;

    protected AdminProductDocument() { }

    public AdminProductDocument(String id, String name, String nameKo, String brand, String category) {
        this.id = id;
        this.name = name;
        this.nameKo = nameKo;
        this.brand = brand;
        this.category = category;
        this.updatedAt = Instant.now();
    }

    public void update(String name, String nameKo, String brand, String category) {
        this.name = name;
        this.nameKo = nameKo;
        this.brand = brand;
        this.category = category;
        this.updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public String getName() { return name; }
    public String getNameKo() { return nameKo; }
    public String getBrand() { return brand; }
    public String getCategory() { return category; }
}
