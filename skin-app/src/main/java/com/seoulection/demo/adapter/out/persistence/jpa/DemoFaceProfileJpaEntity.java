package com.seoulection.demo.adapter.out.persistence.jpa;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/** {@code demo_face_profile}(V20). 어드민에 같은 매핑이 있다. */
@Entity
@Table(name = "demo_face_profile")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DemoFaceProfileJpaEntity {

    @Id
    @Column(length = 32)
    private String code;

    @Column(nullable = false, length = 64)
    private String label;

    @Column(name = "image_url", nullable = false, length = 512)
    private String imageUrl;

    @Column(name = "sort_order", nullable = false, columnDefinition = "integer default 0")
    private int sortOrder;

    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean active;

    String code() { return code; }
    String label() { return label; }
    String imageUrl() { return imageUrl; }
    int sortOrder() { return sortOrder; }
    boolean active() { return active; }
}
