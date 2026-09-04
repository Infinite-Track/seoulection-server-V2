// 사용자 **데이터**의 소유자 — 엔티티·저장소만. identity 안에서 가장 안쪽.
//
// ⚠️ 인증 로직(UserService·AuthException 등)은 여기 없다. 처음엔 "사용자 = 데이터 + 로직"으로 갈랐는데
//    UserService 가 LoginCommand·SocialIdTokenVerifier·AuthException 을 쓰는 게 드러나 경계를 다시 그었다
//    (2026-09-01). 자격증명이 사용자 레코드에 있으므로 **로그인 로직은 사용자 데이터와 뗄 수 없다** —
//    그래서 auth 와 user 를 별도 *서비스*로 나누지 않는 것이기도 하다.
plugins { `java-library` }
dependencies {
    api(project(":platform:web"))
    api(project(":platform:persistence"))
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
}
