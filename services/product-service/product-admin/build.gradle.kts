// 제품 어드민(Write) — 검수 중인 제품을 고친다.
//
// ⚠️ 제품 문서 자체의 쓰기는 MongoDB 로 간다. 사용자가 읽는 products_catalog(Postgres)에
//    어드민이 직접 쓰면 검수 중인 제품이 그대로 공개된다 — 이 시스템에서는 저장소가 곧 단계다.
//
// ⚠️ 성분 사전·제품 성분 특성은 여전히 PostgreSQL 이다. 그건 읽기 모델이 아니라
//    양쪽이 공유하는 참조 데이터라 CQRS 의 분리 대상이 아니다.
plugins { `java-library` }
dependencies {
    api(project(":services:product-service:product-catalog"))
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-validation")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
    compileOnly("org.springframework.boot:spring-boot-starter-data-mongodb")
}
