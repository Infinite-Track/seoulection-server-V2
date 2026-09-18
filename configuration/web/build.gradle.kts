// 웹·영속 계층 공통 설정 — 의존만 걸면 붙는다(자동 설정).
//   · CommonWebExceptionHandler : 서비스 ExceptionAdvice 의 부모. 모든 서비스가 같은 오류 형식으로 응답하게 한다.
//   · BaseEntity + JpaAuditingAutoConfiguration : 생성·수정 시각 자동 기록. JPA 가 있는 서비스에서만 켜진다.
//
// ⚠️ springdoc 을 여기 넣지 말 것 — Jackson 2 를 전이로 끌고 와서(likely-mistakes #14a)
//    한 서비스에 갇힌 오염이 **전 서비스로 번진다**(research.md R1).
// ⚠️ 인증(configuration:security)에 의존하지 않는다 — AuditorAware 같은 인증 컨텍스트 조회는 실행 앱이 등록한다(명세 A-18).
plugins { `java-library` }
dependencies {
    api(project(":common"))
    // compileOnly: 웹·JPA 타입에 기대어 컴파일될 뿐, 제공은 쓰는 서비스가 한다.
    //   웹 스택이 없는 서비스는 없고, JPA 는 @ConditionalOnClass 로 없으면 아무것도 안 켠다(gateway).
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
    // 공통 타임아웃 처리에 필요한 예외 타입을 소비 서비스에도 제공한다.
    implementation("org.springframework:spring-tx")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
}
