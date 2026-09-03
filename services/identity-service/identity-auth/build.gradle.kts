// 토큰 발급·회전·취소 + 로그인·가입. 🔴 이 서비스가 토큰의 유일한 발급자다.
//
// identity-user 에만 의존한다 — legal 을 알 필요가 없다(인증은 동의와 무관하다).
// ⚠️ platform:web 은 platform:security 가 api 로 물려주므로 따로 적지 않는다.
plugins { `java-library` }
dependencies {
    api(project(":services:identity-service:identity-user"))
    api(project(":platform:security"))

    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-validation")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
    compileOnly("org.springframework.boot:spring-boot-starter-data-redis")
    // ⚠️ jjwt 금지 — Jackson 2 를 끌고 온다(likely-mistakes #14).
    compileOnly("org.springframework.security:spring-security-oauth2-jose")
}
