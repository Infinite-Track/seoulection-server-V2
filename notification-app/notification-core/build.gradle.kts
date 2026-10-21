// 알림 도메인의 본체 — 사용자 기능(기기 등록·해제·알림 목록·읽음) + 신규 상품 알림 발송 + 포트·어댑터.
//
// 헥사고날: domain(순수 모델) ← application(port.in 유스케이스 · port.out · service) ← adapter(in: web·scheduler / out: jpa·client·push).
// 🔴 notification-admin → notification-core 방향만 허용한다. core 가 admin 을 알면 순환이다.
//    관리자 기능도 저장소는 core 의 out 포트(DeviceRegistrationRepository)를 그대로 쓴다 — 같은 DB 라 저장소를 따로 두지 않는다.
plugins { `java-library` }
dependencies {
    api(project(":configuration:web"))
    api(project(":configuration:persistence"))
    api(project(":configuration:security"))
    // 회원 탈퇴·피부분석 만료 이벤트 소비(adapter.in.kafka). 실행 모듈의 application.properties 에 공통 yml import 도 필요하다.
    api(project(":configuration:kafka"))
    // ⚠️ 스타터는 조립 모듈(notification-app)이 실제로 제공한다 — 여기서는 컴파일에만 쓴다.
    compileOnly("org.springframework.boot:spring-boot-starter-validation")
    // FCM 서비스 계정 JWT 서명(GoogleAccessTokenProvider). ⚠️ jjwt 금지 — Jackson 2 를 끌고 온다(#14).
    compileOnly("org.springframework.security:spring-security-oauth2-jose")
}
