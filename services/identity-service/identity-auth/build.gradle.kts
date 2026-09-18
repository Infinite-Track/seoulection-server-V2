// 토큰 발급·회전·취소 + 로그인·가입. 🔴 이 서비스가 토큰의 유일한 발급자다.
//
// 🔴 사용자 저장소를 직접 보지 않는다 — application.port.out.UserAccountPort 를 정의하고 identity-core 가 구현한다.
//    예전에는 identity-user 에 의존했는데, user·legal·app 을 identity-core 로 합치자 core → auth → core 순환이 되어
//    방향을 뒤집었다(2026-09-17). 여기에 identity-core 의존을 추가하지 말 것.
// ⚠️ 순수 common(ApiResponse 등)은 configuration:security 가 api 로 물려주므로 따로 적지 않는다.
plugins { `java-library` }
dependencies {
    api(project(":configuration:security"))

    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-validation")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
    compileOnly("org.springframework.boot:spring-boot-starter-data-redis")
    // ⚠️ jjwt 금지 — Jackson 2 를 끌고 온다(likely-mistakes #14).
    compileOnly("org.springframework.security:spring-security-oauth2-jose")
}
