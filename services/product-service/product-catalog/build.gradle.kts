// 제품 조회(Read) — 사용자에게 보이는 카탈로그. PostgreSQL 만 안다.
//
// CQRS 의 읽기 쪽이다. 여기 MongoDB 의존성이 들어가면 분리한 의미가 없어진다 —
// 어드민이 쓰는 저장소와 사용자가 읽는 저장소를 갈라 두는 것이 목적이다.
// 🔴 product-admin → product-catalog 방향만 허용한다. 반대가 생기면 순환이다.
plugins { `java-library` }
dependencies {
    api(project(":common:web"))
    api(project(":common:security"))
    api(project(":common:persistence"))
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-validation")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
    compileOnly("org.springframework.boot:spring-boot-starter-data-redis")
    compileOnly("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.6")
}
