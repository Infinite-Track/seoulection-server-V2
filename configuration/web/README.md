# configuration:web

웹·영속 계층의 공통 **Spring 설정**. 의존만 걸면 붙는다(자동 설정) — 서비스가 복사해 둘 클래스가 없다.

## 예외 처리

`CommonWebExceptionHandler`는 공통 웹 예외 처리의 부모 클래스다. 자체적으로 `@RestControllerAdvice` 빈이
되지 않으므로, 각 실행 애플리케이션이 서비스 advice로 상속해 등록한다.

```java
@RestControllerAdvice
public class ProductExceptionAdvice extends CommonWebExceptionHandler {
    // ProductException 같은 서비스 전용 예외만 추가한다.
}
```

부모 클래스는 요청 검증·JSON 파싱·파라미터 형식·파일 업로드·최종 500과 공통 `DomainException` 변환을
제공한다. 서비스별 advice가 도메인 예외를 우선 처리하고, 상속받은 공통 메서드가 나머지 오류를 처리한다.
계약 타입은 `common`에서 가져오며, 도메인별 예외 클래스를 참조하지 않는다.

## 영속성

| 책임 | 위치 |
| --- | --- |
| 생성·수정 시각과 JPA 매핑 (`@CreatedDate`, `@LastModifiedDate`, `AuditingEntityListener`) | `BaseEntity` |
| `@EnableJpaAuditing` | `JpaAuditingAutoConfiguration` — JPA 가 클래스패스에 있으면 자동으로 켜진다 |
| 로그인 계정을 읽는 `AuditorAware` 구현 및 빈 등록 | 인증에 접근할 수 있는 실행 앱 |
| 삭제 여부·삭제 시각 | 필요한 엔티티 또는 별도 선택형 타입 |

서비스는 `JpaAuditingConfig` 를 두지 않는다(2026-09-18 이전에는 서비스마다 복사본이 있었고, 빠뜨리면
시각이 조용히 null 로 남았다). 서비스가 `AuditorAware` 를 함께 등록하려고 직접 `@EnableJpaAuditing` 을 두면
자동 설정은 물러난다.

이 모듈은 `configuration:security` 를 참조하지 않는다. 작성자·수정자 추적을 도입할 때도 `AuditorAware` 구현은
실행 앱이 제공하고, 익명 요청·회원 가입·배치 작업의 감사 주체는 앱이 결정한다.

`UserJpaEntity`(identity)는 도메인 객체로부터 영속 객체를 다시 만드는 저장 경로를 사용하므로 `BaseEntity`
를 상속하지 않고 수정 시각만 Auditing 으로 관리한다 — merge 시 생성 시각이 null 로 덮이기 때문이다.

⚠️ springdoc 을 여기 넣지 말 것 — Jackson 2 를 전이로 끌고 와서 한 서비스에 갇힌 오염이 전 서비스로 번진다.
