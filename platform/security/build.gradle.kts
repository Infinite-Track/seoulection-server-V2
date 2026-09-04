// 인증 그 자체 — 필터·토큰 검증·요청 주체. 모든 서비스가 "같은 방식으로" 인증하게 하는 것이 목적.
// 복제하면 서비스마다 인증이 조용히 어긋난다.
//
// ⚠️ 인증 **정책**(공개 경로 목록·CORS)은 여기 없다. 서비스마다 다르다(research.md R13).
plugins { `java-library` }

dependencies {
    api(project(":platform:web"))

    // api 인 이유: 이 모듈을 쓰는 서비스는 예외 없이 @AuthenticationPrincipal 로 AuthenticatedUser 를 받는다.
    // 소비자마다 다시 선언하게 두면 중복이고, 빠뜨리면 컴파일 에러로만 알게 된다.
    // ⚠️ 스타터가 아니라 core 다 — config·web·crypto 는 서비스가 자기 필요에 따라 정한다.
    api("org.springframework.security:spring-security-core")

    // 아래는 compileOnly — **소비자마다 필요 여부가 갈린다.**
    //   토큰 모드(게이트웨이·identity): JWT 검증 + Redis 취소 조회를 한다 → 필요
    //   헤더 모드(skin·product·알림):   토큰을 보지 않는다 → 불필요
    // api 로 올리면 헤더 모드 서비스에 JWT·Redis 가 강제로 딸려간다.
    compileOnly("org.springframework.boot:spring-boot-starter-security")
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    // ⚠️ jjwt 를 쓰지 말 것 — Jackson 2 를 끌고 온다(likely-mistakes #14).
    compileOnly("org.springframework.security:spring-security-oauth2-jose")
    compileOnly("org.springframework:spring-tx")               // DataAccessException(저장소 장애 판정)
    compileOnly("org.springframework.boot:spring-boot-starter-data-redis")

    // ⚠️ compileOnly 는 **테스트 컴파일 클래스패스에 안 올라온다.** 이 모듈의 테스트는 스스로 제공해야 한다.
    testImplementation("org.springframework.boot:spring-boot-starter-security")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
