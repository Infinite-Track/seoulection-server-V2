// 사용자 쪽 제품 서비스 — 조회 카탈로그, 찜(like), 행동 로그(productevent). **실행 모듈**(bootJar).
//
// CQRS 의 읽기 쪽이고 **product-db 의 스키마 주인**이다(Flyway 는 여기서만 돈다 — db/migration).
// 🔴 MongoDB 의존성을 넣지 말 것. 어드민이 쓰는 저장소와 사용자가 읽는 저장소를 갈라 두는 것이 목적이고,
//    Mongo 가 죽어도 사용자 조회는 살아 있어야 한다. Mongo 를 아는 건 product-admin 뿐이다.
// 🔴 product-admin 과 서로 의존하지 않는다 — 둘은 각자 뜨는 프로세스고, 공유하는 것은 product-db 스키마뿐이다.
//
// ⚠️ like·productevent 를 별도 모듈로 쪼개지 않는다. 셋 다 같은 JPA/Postgres 스택이라
//    모듈로 갈라도 얻는 것이 방향 강제뿐인데, 그건 패키지 경계로 지킬 수 있다.
//    내부 방향: like → product, productevent (역방향 없음, 2026-09-08 확인).
//    userdeletion(회원 탈퇴 이벤트 소비, 2026-10-15) → like, productevent — 역방향 없음.
plugins {
	// java · io.spring.dependency-management · toolchain · repositories 는 루트 build.gradle.kts 의
	// subprojects 블록이 전 모듈에 준다. 여기 있는 건 "이 모듈은 배포 단위"라는 선언뿐이다.
	id("org.springframework.boot")
}

group = "com.seoulection"
version = "0.0.1-SNAPSHOT"

dependencies {
	// 공통 설정(소스 의존). web=예외 핸들러 부모(webmvc 포함), persistence=BaseEntity·JPA 감사(data-jpa 포함).
	implementation(project(":configuration:web"))
	implementation(project(":configuration:persistence"))
	implementation(project(":configuration:security"))
	// 회원 탈퇴 이벤트(identity.user.deleted.v1) 소비. 공통 기본값·계약 이벤트 팩토리를 쓰려면 application.properties 의 import 도 필요하다.
	implementation(project(":configuration:kafka"))
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.6")
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	// Prometheus 스크레이프 형식(/actuator/prometheus). runtimeOnly인 이유는 코드에서 import할 일이
	// 없기 때문이다 — 클래스패스에 있기만 하면 Boot가 엔드포인트를 자동 구성한다.
	// ⚠️ Boot 4의 actuator 스타터가 spring-boot-starter-micrometer-metrics를 이미 품고 있어
	//    그쪽은 따로 선언하지 않는다(pom 확인 2026-08-12).
	// ✅ 이 의존성은 Jackson 2를 끌고 오지 않는다 — runtimeClasspath의 jackson 목록을
	//    추가 전후로 비교해 동일함을 확인했다(#14·#14a로 두 번 당한 함정이라 매번 확인한다).
	runtimeOnly("io.micrometer:micrometer-registry-prometheus")
	// 스키마는 이제 db/migration/*.sql 이 유일한 출처다(ddl-auto=validate).
	// ⚠️ Flyway 10+ 는 DB별 모듈이 분리돼 있다 — flyway-core 만 넣으면 런타임에
	//    "No database found to handle jdbc:postgresql" 로 실패한다.
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-database-postgresql")
	implementation("org.springframework.boot:spring-boot-starter-data-redis")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	// JWT 발급·검증. ⚠️ io.jsonwebtoken(jjwt)를 쓰지 말 것 — jjwt-jackson이 Jackson 2를 끌고 와
	// 이 프로젝트(Jackson 3, tools.jackson.*)의 클래스패스를 오염시킨다. 근거: specs/002-jwt-auth/research.md R1.
	implementation("org.springframework.security:spring-security-oauth2-jose")
	runtimeOnly("org.postgresql:postgresql")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.springframework.security:spring-security-test")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testImplementation("org.testcontainers:testcontainers-kafka")
	// ⚠️ Redis용 Testcontainers 모듈은 없다(TC 2.0 BOM에 testcontainers-redis 부재).
	// GenericContainer("redis:8") + @ServiceConnection으로 붙인다 — research.md R3.
}

// Docker 빌드에서 "의존성 내려받기"를 소스 복사보다 먼저 끝내기 위한 태스크(Dockerfile 2단계).
// 이것만으로 build.gradle.kts가 안 바뀌는 한 의존성 레이어가 통째로 캐시된다.
// ⚠️ `gradlew dependencies`를 쓰면 안 된다 — 그건 의존성 "그래프"만 렌더링해서 POM 메타데이터만 받고,
//    정작 덩치 큰 jar는 안 받는다. 파일을 실제로 받으려면 configuration을 resolve해야 한다.
// bootJar에 필요한 것만 담는다(test 계열 제외) — Testcontainers·JUnit은 런타임 이미지에 불필요하다.


tasks.withType<Test> {
    // 내부 API(/internal/**)의 서비스 키(ServiceKeyFilter) — 운영과 같은 주입 경로(환경변수)를 태운다. 테스트 전용 값.
    // ⚠️ 빠뜨리면 내부 API 테스트가 전부 403 이 된다(필터는 빈 키를 fail-closed 로 거부).
    // src/test/resources/application.properties 로 주지 않는 이유: main 의 파일을 통째로 가린다(#34).
    environment("SERVICE_API_KEY", "test-only-service-key")
    // Kafka 주소는 TestcontainersConfiguration 의 컨테이너(@ServiceConnection)가 덮어쓴다. 이 값은 공통 설정의
    // ${KAFKA_BOOTSTRAP_SERVERS} 자리표시자를 채우는 용도일 뿐이다 — 없으면 "Could not resolve placeholder" 로 죽는다.
    environment("KAFKA_BOOTSTRAP_SERVERS", "replaced-by-testcontainers:9092")
}
