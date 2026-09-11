// 유일한 외부 진입점. 라우팅 + 토큰의 서명·만료 검사만 한다.
//
// 🔴 여기에 도메인 로직을 두지 말 것. 게이트웨이가 무언가를 "판단"하기 시작하면
//    그 판단이 서비스의 판단과 갈리는 날이 오고, 어느 쪽이 옳은지 아무도 모르게 된다.
// 🔴 취소(로그아웃·세대) 검사는 **하지 않는다**(research.md R3). 하류 서비스가 계속 판정한다.
//    → Redis 의존이 여기 없다. 들이려 하기 전에 R3 를 다시 읽을 것.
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
    // 토큰의 서명·만료 검사용(Nimbus). 🔴 jjwt 를 쓰지 말 것 — Jackson 2 를 끌고 온다(#14).
    implementation("org.springframework.security:spring-security-oauth2-jose")
    // 게이트웨이가 **직접 만드는** 오류 응답도 ApiResponse 형식이어야 한다(FR-003, T021).
    implementation(project(":common:web"))

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
}
