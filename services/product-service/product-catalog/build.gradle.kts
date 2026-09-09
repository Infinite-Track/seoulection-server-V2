// 사용자 쪽 제품 도메인 — 조회 카탈로그, 찜(like), 행동 로그(productevent). PostgreSQL 만 안다.
//
// CQRS 의 읽기 쪽이다. 여기 MongoDB 의존성이 들어가면 분리한 의미가 없어진다 —
// 어드민이 쓰는 저장소와 사용자가 읽는 저장소를 갈라 두는 것이 목적이다.
// 🔴 product-admin → product-catalog 방향만 허용한다. 반대가 생기면 순환이다.
//
// ⚠️ like·productevent 를 별도 모듈로 쪼개지 않는다. 셋 다 같은 JPA/Postgres 스택이라
//    모듈로 갈라도 얻는 것이 방향 강제뿐인데, 그건 패키지 경계로 지킬 수 있다.
//    모듈은 <b>의존성이 실제로 다를 때</b>(product-admin 의 Mongo) 값을 한다.
//    내부 방향: like → product, productevent (역방향 없음, 2026-09-08 확인).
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
