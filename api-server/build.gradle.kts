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
	implementation("org.springframework.boot:spring-boot-starter-data-jpa")
	implementation("org.springframework.boot:spring-boot-starter-data-mongodb")
	implementation("org.springframework.boot:spring-boot-starter-data-redis")
	implementation("org.springframework.boot:spring-boot-starter-security")
	implementation("org.springframework.boot:spring-boot-starter-validation")
	implementation("org.springframework.boot:spring-boot-starter-webmvc")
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

tasks.withType<Test> {
	useJUnitPlatform()
	// 테스트 전용 JWT 시크릿(운영 키 아님). 운영과 동일한 주입 경로(${JWT_SECRET})를 그대로 태운다 —
	// application.properties의 jwt.secret엔 기본값이 없어야 하므로(FR-019: 미주입 시 기동 실패),
	// 테스트도 환경변수로 준다. HS256이라 32바이트 이상이어야 한다.
	environment("JWT_SECRET", "test-only-secret-key-not-for-production-32b+")
}
