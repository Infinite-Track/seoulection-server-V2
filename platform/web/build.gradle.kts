// 응답 봉투(ApiResponse). 모든 서비스가 같은 형식으로 응답하게 하는 것이 목적.
//
// ⚠️ springdoc 을 여기 넣지 말 것 — Jackson 2 를 전이로 끌고 와서(likely-mistakes #14a)
//    지금 api-server 하나에 갇힌 오염이 **전 서비스로 번진다**(research.md R1).
plugins { `java-library` }
dependencies {
    // 공통 예외 처리(CommonExceptionHandler)가 웹 타입에 기댄다.
    // compileOnly: 이 라이브러리를 쓰는 서비스가 어차피 웹 스택을 갖는다 — 우리가 정할 일이 아니다.
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
}
