// 유일한 외부 진입점. 라우팅 + 토큰의 서명·만료 검사만 한다.
//
// 🔴 여기에 도메인 로직을 두지 말 것. 게이트웨이가 무언가를 "판단"하기 시작하면
//    그 판단이 서비스의 판단과 갈리는 날이 오고, 어느 쪽이 옳은지 아무도 모르게 된다.
// 🔴 취소(로그아웃·세대) 검사는 **하지 않는다**(research.md R3). 하류 서비스가 계속 판정한다.
//    → Redis 의존이 여기 없다. 들이려 하기 전에 R3 를 다시 읽을 것.
plugins {
    id("org.springframework.boot")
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
    // ⚠️ -webflux 변형이 아니라 **-webmvc**(서블릿)다. 이 저장소 전체가 서블릿 스택이고
    //    Java 17 이라 가상 스레드도 없다(R2). 바꾸려면 R2 를 먼저 뒤집을 것.
    implementation("org.springframework.cloud:spring-cloud-starter-gateway-server-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-security")
    // 토큰의 서명·만료 검사용(Nimbus). 🔴 jjwt 를 쓰지 말 것 — Jackson 2 를 끌고 온다(#14).
    implementation("org.springframework.security:spring-security-oauth2-jose")
    // 게이트웨이가 **직접 만드는** 오류 응답도 ApiResponse 형식이어야 한다(FR-003, T021).
    implementation(project(":platform:web"))

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
}
