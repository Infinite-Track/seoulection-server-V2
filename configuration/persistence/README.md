# configuration:persistence

영속 계층의 공통 **Spring 설정**. 이 모듈에 의존하면 `spring-boot-starter-data-jpa` 가 함께 온다 —
"의존한다 = JPA 를 쓴다". 서비스가 스타터를 따로 적지 않는다.

| 책임 | 위치 |
| --- | --- |
| 생성·수정 시각과 JPA 매핑 (`@CreatedDate`, `@LastModifiedDate`, `AuditingEntityListener`) | `BaseEntity` |
| `@EnableJpaAuditing` | `JpaAuditingAutoConfiguration` — 자동 설정. 의존만 걸면 켜진다 |
| 로그인 계정을 읽는 `AuditorAware` 구현 및 빈 등록 | 인증에 접근할 수 있는 실행 앱 |
| 삭제 여부·삭제 시각 | 필요한 엔티티 또는 별도 선택형 타입 |

서비스는 `JpaAuditingConfig` 를 두지 않는다(2026-09-18 이전에는 서비스마다 복사본이 있었고, 빠뜨리면
시각이 조용히 null 로 남았다). 서비스가 `AuditorAware` 를 함께 등록하려고 직접 `@EnableJpaAuditing` 을 두면
자동 설정은 물러난다(`@ConditionalOnMissingBean(name = "jpaAuditingHandler")`).

이 모듈은 `configuration:security` 를 참조하지 않는다. 작성자·수정자 추적을 도입할 때도 `AuditorAware` 구현은
실행 앱이 제공하고, 익명 요청·회원 가입·배치 작업의 감사 주체는 앱이 결정한다.

`UserJpaEntity`(identity)는 도메인 객체로부터 영속 객체를 다시 만드는 저장 경로를 사용하므로 `BaseEntity`
를 상속하지 않고 수정 시각만 Auditing 으로 관리한다 — merge 시 생성 시각이 null 로 덮이기 때문이다.
