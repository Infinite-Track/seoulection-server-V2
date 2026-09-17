// 알림 관리자(Write) — 운영자가 직접 하는 쓰기. 지금은 기기 토큰의 강제 생성·삭제.
//
// 🔴 사용자가 스스로 하는 쓰기(내 기기 등록·해제·읽음)는 여기 오지 않는다 — notification-core 의 몫이다.
// 🔴 입구는 /internal/v1/admin/** 뿐이다. 서비스 키(ServiceKeyFilter)로 잠기고 게이트웨이는 라우팅하지 않는다.
//    호출자는 백오피스(seoulection-admin)다.
// 방향: notification-admin → notification-core 한쪽뿐.
plugins { `java-library` }
dependencies {
    api(project(":services:notification-service:notification-core"))
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-validation")
}
