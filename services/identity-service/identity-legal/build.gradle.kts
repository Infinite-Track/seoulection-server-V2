// 법적 동의 기록. identity-user 에만 의존한다.
// ⚠️ 동의는 identity 가 소유한다 — 알림 수신 동의도 여기 온다(명세 A-15).
//
// ⚠️ platform:web 과 spring-security-core 는 platform:security 가 api 로 물려주므로 따로 적지 않는다.
plugins { `java-library` }
dependencies {
    api(project(":services:identity-service:identity-user"))
    // 동의 조회는 요청 주체를 알아야 한다(@AuthenticationPrincipal AuthenticatedUser)
    api(project(":platform:security"))

    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-validation")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
}
