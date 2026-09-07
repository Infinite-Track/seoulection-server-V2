# 영속성 공통 모듈

`common:persistence`는 JPA 기술 의존을 허용하는 인프라 공통 모듈이다.
순수 도메인/core 모듈이 아니며, `infrastructure.persistence`의 JPA 엔티티에서 사용한다.

| 책임 | 위치 |
| --- | --- |
| 생성·수정 시각과 JPA 매핑 | 공통 `BaseEntity` |
| `@CreatedDate`, `@LastModifiedDate`, `AuditingEntityListener` | 공통 `BaseEntity` |
| `@EnableJpaAuditing` | 각 실행 앱의 `JpaAuditingConfig` |
| 작성자·수정자 필드가 필요한 경우 | 별도 선택형 영속 타입 |
| 로그인 계정을 읽는 `AuditorAware` 구현 및 빈 등록 | 인증에 접근할 수 있는 실행 앱 |
| 삭제 여부·삭제 시각 | 필요한 엔티티 또는 별도 선택형 타입 |

현재는 작성자·수정자 필드가 없으므로 `AuditorAware` 구현을 추가하지 않는다.
도입할 때는 Spring Data의 `AuditorAware<T>` 인터페이스를 사용하며, 공통 모듈에서
SecurityContext나 `common:security`를 참조하지 않는다. 실행 앱이 구현 빈을 제공하고
필요하면 `@EnableJpaAuditing(auditorAwareRef = "...")`로 선택한다.
익명 요청·회원 가입·배치 작업의 감사 주체와 ID 타입도 도입 시 앱에서 결정한다.

삭제 처리는 현재 `UserJpaEntity`에 한정되어 있으며 `BaseEntity`에 전파하지 않는다.
재사용이 필요해질 때 선택형 타입으로 분리한다. Hibernate의 삭제 SQL과 필터 정책은
해당 테이블의 영속 엔티티가 소유한다.

`UserJpaEntity`는 도메인 객체로부터 영속 객체를 다시 만드는 저장 경로를 사용하므로
생성 시각을 직접 보존하고 수정 시각만 Auditing으로 관리한다. 일괄적으로
`BaseEntity` 상속으로 바꾸면 merge 시 생성 시각이 메모리에서 사라질 수 있다.
