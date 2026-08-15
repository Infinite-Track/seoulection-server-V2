plugins {
	java
	id("org.springframework.boot") version "4.1.0"
	id("io.spring.dependency-management") version "1.1.7"
}

group = "com.seoulection"
version = "0.0.1-SNAPSHOT"

java {
	toolchain {
		languageVersion = JavaLanguageVersion.of(17)
	}
}

repositories {
	mavenCentral()
}

dependencies {
	implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.6")
	implementation("org.springframework.boot:spring-boot-starter-actuator")
	// Prometheus 스크레이프 형식(/actuator/prometheus). runtimeOnly인 이유는 코드에서 import할 일이
	// 없기 때문이다 — 클래스패스에 있기만 하면 Boot가 엔드포인트를 자동 구성한다.
	// ⚠️ Boot 4의 actuator 스타터가 spring-boot-starter-micrometer-metrics를 이미 품고 있어
	//    그쪽은 따로 선언하지 않는다(pom 확인 2026-08-12).
	// ✅ 이 의존성은 Jackson 2를 끌고 오지 않는다 — runtimeClasspath의 jackson 목록을
	//    추가 전후로 비교해 동일함을 확인했다(#14·#14a로 두 번 당한 함정이라 매번 확인한다).
	runtimeOnly("io.micrometer:micrometer-registry-prometheus")
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	// 스키마는 이제 db/migration/*.sql 이 유일한 출처다(ddl-auto=validate).
	// ⚠️ Flyway 10+ 는 DB별 모듈이 분리돼 있다 — flyway-core 만 넣으면 런타임에
	//    "No database found to handle jdbc:postgresql" 로 실패한다.
	implementation("org.springframework.boot:spring-boot-starter-flyway")
	implementation("org.flywaydb:flyway-database-postgresql")
	implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
	implementation("org.springframework.boot:spring-boot-starter-data-redis")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
	// 비회원 추천 A/B 플래그를 서버에서도 같은 distinct ID로 다시 평가한다.
	// 2.10.0은 Gson/OkHttp 기반이라 이 프로젝트의 Jackson 3 클래스패스를 오염시키지 않는다.
	implementation("com.posthog:posthog-server:2.10.0")
	// JWT 발급·검증. ⚠️ io.jsonwebtoken(jjwt)를 쓰지 말 것 — jjwt-jackson이 Jackson 2를 끌고 와
	// 이 프로젝트(Jackson 3, tools.jackson.*)의 클래스패스를 오염시킨다. 근거: specs/002-jwt-auth/research.md R1.
	implementation("org.springframework.security:spring-security-oauth2-jose")
	runtimeOnly("org.postgresql:postgresql")
	compileOnly("org.projectlombok:lombok")
	annotationProcessor("org.projectlombok:lombok")
	testImplementation("org.springframework.boot:spring-boot-starter-validation-test")
	testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
	testImplementation("org.springframework.boot:spring-boot-testcontainers")
	testImplementation("org.springframework.security:spring-security-test")
	testImplementation("org.testcontainers:testcontainers-junit-jupiter")
	testImplementation("org.testcontainers:testcontainers-postgresql")
	testImplementation("org.testcontainers:testcontainers-mongodb")
	// ⚠️ Redis용 Testcontainers 모듈은 없다(TC 2.0 BOM에 testcontainers-redis 부재).
	// GenericContainer("redis:8") + @ServiceConnection으로 붙인다 — research.md R3.
	testCompileOnly("org.projectlombok:lombok")
	testRuntimeOnly("org.junit.platform:junit-platform-launcher")
	testAnnotationProcessor("org.projectlombok:lombok")
}

// Docker 빌드에서 "의존성 내려받기"를 소스 복사보다 먼저 끝내기 위한 태스크(Dockerfile 2단계).
// 이것만으로 build.gradle.kts가 안 바뀌는 한 의존성 레이어가 통째로 캐시된다.
// ⚠️ `gradlew dependencies`를 쓰면 안 된다 — 그건 의존성 "그래프"만 렌더링해서 POM 메타데이터만 받고,
//    정작 덩치 큰 jar는 안 받는다. 파일을 실제로 받으려면 configuration을 resolve해야 한다.
// bootJar에 필요한 것만 담는다(test 계열 제외) — Testcontainers·JUnit은 런타임 이미지에 불필요하다.
tasks.register("resolveDependencies") {
	doLast {
		listOf("compileClasspath", "runtimeClasspath", "annotationProcessor")
			.forEach { configurations.getByName(it).resolve() }
	}
}

tasks.withType<Test> {
	useJUnitPlatform()
	// 테스트 전용 JWT 시크릿(운영 키 아님). 운영과 동일한 주입 경로(${JWT_SECRET})를 그대로 태운다 —
	// application.properties의 jwt.secret엔 기본값이 없어야 하므로(FR-019: 미주입 시 기동 실패),
	// 테스트도 환경변수로 준다. HS256이라 32바이트 이상이어야 한다.
	environment("JWT_SECRET", "test-only-secret-key-not-for-production-32b+")
}
