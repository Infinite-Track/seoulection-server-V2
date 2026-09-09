// 응답 봉투(ApiResponse). 모든 서비스가 같은 형식으로 응답하게 하는 것이 목적.
//
// ⚠️ springdoc 을 여기 넣지 말 것 — Jackson 2 를 전이로 끌고 와서(likely-mistakes #14a)
//    지금 api-server 하나에 갇힌 오염이 **전 서비스로 번진다**(research.md R1).
plugins { `java-library` }
dependencies {
    api(project(":common:contract"))
    // 공통 예외 처리(GlobalExceptionHandler)가 웹 타입에 기댄다.
    // compileOnly: 이 라이브러리를 쓰는 서비스가 어차피 웹 스택을 갖는다 — 우리가 정할 일이 아니다.
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    // 공통 타임아웃 처리에 필요한 예외 타입을 소비 서비스에도 제공한다.
    implementation("org.springframework:spring-tx")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
