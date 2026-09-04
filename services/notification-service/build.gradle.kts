// 알림 서비스 — 신규 상품 알림(푸시).
//
// 🔴 **다른 서비스의 저장소를 직접 보지 않는다**(FR-023a). 상품·사용자·동의는 전부 그 주인 서비스의
//    내부 API 로 물어본다. 그래서 여기 JPA 는 자기 테이블(기기 등록·알림 이력)만 다룬다.
//
// ⚠️ 푸시 제공자 SDK 는 **Jackson 2 를 끌고 온다**(research.md R9). 이 서비스의 클래스패스에서 멈추므로
//    괜찮지만, 절대 platform/* 로 올리지 말 것 — 올리면 전 서비스로 번진다.
plugins {
    id("org.springframework.boot")
    id("io.spring.dependency-management")
}
dependencies {
    implementation(project(":platform:web"))
    implementation(project(":platform:security"))
    implementation(project(":platform:persistence"))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
}
