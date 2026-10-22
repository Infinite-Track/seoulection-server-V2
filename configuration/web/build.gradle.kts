// 웹 계층 공통 설정 — CommonWebExceptionHandler(서비스 ExceptionAdvice 의 부모).
// 모든 서비스가 같은 오류 형식으로 응답하게 하는 것이 목적.
//
// api 인 이유: 이 모듈에 의존한다 = 웹 서비스다. 서비스가 webmvc 스타터를 따로 적지 않아도 따라온다.
// ⚠️ springdoc 을 여기 넣지 말 것 — Jackson 2 를 전이로 끌고 와서(likely-mistakes #14a)
//    한 서비스에 갇힌 오염이 **전 서비스로 번진다**(research.md R1).
plugins { `java-library` }
dependencies {
    api(project(":common"))
    api("org.springframework.boot:spring-boot-starter-webmvc")
    // 공통 타임아웃 처리에 필요한 예외 타입을 소비 서비스에도 제공한다.
    implementation("org.springframework:spring-tx")
    // 요청 ID = OTel agent 의 trace id(AgentTrace). API 만 — 구현은 운영에서 agent 가 이어 붙이고, 없으면 no-op 이다.
    // ⚠️ SDK 를 넣지 말 것. agent 와 앱 SDK 가 둘 다 trace 를 만들면 같은 요청이 두 번 기록된다.
    implementation("io.opentelemetry:opentelemetry-api")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
