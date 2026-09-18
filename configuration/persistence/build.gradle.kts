// 영속 계층 공통 설정 — 생성·수정 시각 자동 기록(BaseEntity + JpaAuditingAutoConfiguration).
//
// api 인 이유: 이 모듈에 의존한다 = JPA 를 쓴다. 서비스가 data-jpa 스타터를 따로 적지 않아도 따라온다.
//   (옛 common:persistence 는 compileOnly 라 서비스마다 스타터를 다시 선언해야 했다.)
// ⚠️ 인증(configuration:security)에 의존하지 않는다 — 로그인 계정을 읽는 AuditorAware 구현체는
//    실행 앱이 빈으로 제공하고, 여기는 Spring Data 계약만 쓴다(명세 A-18).
plugins { `java-library` }
dependencies {
    api("org.springframework.boot:spring-boot-starter-data-jpa")
}
