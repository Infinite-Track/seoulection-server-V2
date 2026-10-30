// 유일한 외부 진입점. 라우팅 + 토큰의 서명·만료 검사만 한다.
//
// 🔴 여기에 도메인 로직을 두지 말 것. 게이트웨이가 무언가를 "판단"하기 시작하면
//    그 판단이 서비스의 판단과 갈리는 날이 오고, 어느 쪽이 옳은지 아무도 모르게 된다.
// 🔴 토큰의 **전체 검증**(서명·만료·취소·세대)을 여기서 한다(research.md R3, T038o).
//    header 모드 서비스(skin·product·notification)는 토큰을 보지 않고 게이트웨이가 붙인 신원 헤더를 믿는다.
//    → 게이트웨이가 빠뜨린 검사는 **어디서도 다시 하지 않는다.** 검증 구현은 configuration:security 하나만 쓴다.
plugins {
    id("org.springframework.boot")
    // 🔴 이 줄은 루트 subprojects 와 중복처럼 보이지만 **지우면 빌드 스크립트가 컴파일 실패**한다.
    //    아래 dependencyManagement { } 접근자는 "이 스크립트의 plugins 블록에서 적용된" 경우에만
    //    생성된다(루트의 apply(plugin=...) 로는 안 생긴다). 다른 앱 모듈에는 그래서 없다.
    id("io.spring.dependency-management")
}

// Spring Cloud 릴리즈 트레인. ⚠️ Boot 버전과 짝이 맞아야 한다 —
//    2025.1.2 (Oakwood) 가 Boot 4.1.0 호환을 명시한다(research.md R1, 2026-09-01 실측 검증).
val springCloudVersion = "2025.1.2"

dependencyManagement {
    imports {
        mavenBom("org.springframework.cloud:spring-cloud-dependencies:$springCloudVersion")
    }
}

dependencies {
    // ⚠️ -webflux 변형이 아니라 **-webmvc**(서블릿)다. 이 저장소 전체가 서블릿 스택이다(R2).
    //    바꾸려면 R2 를 먼저 뒤집을 것. (JDK 25 로 올리며 R2 의 "가상 스레드가 없다" 근거는 사라졌지만
    //     결론은 그대로다 — 가상 스레드는 WebFlux 를 고를 이유를 줄이지 늘리지 않는다.)
    implementation("org.springframework.cloud:spring-cloud-starter-gateway-server-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    // 게이트웨이가 **직접 만드는** 오류 응답도 ApiResponse 형식이어야 한다(FR-003, T021).
    implementation(project(":common"))
    // 토큰 검증 — identity·api-server 와 **같은 구현**(NimbusTokenVerifier)을 쓴다.
    // 게이트웨이 전용 검증기를 따로 두면 두 구현이 조용히 어긋난다(취소 검사를 한쪽만 하는 식).
    implementation(project(":configuration:security"))
    // 요청 로그·요청 ID(RequestLoggingFilter, V1 #75) — 유일한 외부 진입점이라 401 로 막힌 요청까지 여기서만 남는다.
    // 자동 설정으로 붙으므로 스캔 범위(GatewayApplication)는 넓히지 않는다. 예외 핸들러 부모는 상속하지 않으니 쓰이지 않는다.
    implementation(project(":configuration:web"))
    // ⚠️ configuration:security 는 아래 둘을 compileOnly 로만 갖는다 — **쓰는 쪽이 제공**해야 한다(#34).
    //    빠뜨리면 컴파일은 되고 기동 시 NoClassDefFoundError 가 난다.
    //    jose: 서명·만료 검사(Nimbus). 🔴 jjwt 를 쓰지 말 것 — Jackson 2 를 끌고 온다(#14).
    //    redis: 블랙리스트(로그아웃)·세대(비밀번호 변경) 조회. identity 와 **같은 Redis** 여야 한다.
    implementation("org.springframework.security:spring-security-oauth2-jose")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    // JVM·Tomcat 지표(/actuator/prometheus) — 부하테스트에서 gateway 가 OOMKilled 됐는데 힙/비힙을 가를 지표가 없었다.
    // 🔴 관리 포트(MANAGEMENT_PORT)에서만 연다(GatewaySecurityConfig 의 관리 체인). 앱 포트는 인터넷에 열린 ALB 뒤다.
    // runtimeOnly 인 이유는 product·skin 과 같다 — 클래스패스에 있기만 하면 Boot 가 엔드포인트를 자동 구성한다.
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
    // TraceparentFilterTest 가 agent 대신 span 을 직접 둔다. 운영 코드는 AgentTrace(configuration:web) 를 거쳐서만 쓴다.
    testImplementation("io.opentelemetry:opentelemetry-api")
    // 취소·세대 검사가 실제 Redis 를 본다. ⚠️ Redis 용 Testcontainers 모듈은 없다(#15) —
    // GenericContainer("redis:8") + @ServiceConnection(name = "redis").
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
}
