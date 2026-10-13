# configuration:web

웹 계층의 공통 **Spring 설정**. 이 모듈에 의존하면 `spring-boot-starter-webmvc` 가 함께 온다.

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

## 요청 로그·요청 ID

`RequestLoggingFilter`가 요청마다 한 줄(메서드·경로·상태·소요시간)을 남기고, 요청 ID를 MDC(`requestId`)와
`X-Request-Id` 응답 헤더에 넣는다. 이 모듈에 의존하면 **자동 설정**(`RequestLoggingAutoConfiguration`)으로
붙는다 — 서비스가 스캔 범위를 맞출 필요가 없다. Security 필터체인보다 바깥이라 401/403 으로 거부된 요청도 남는다.

요청 ID는 안전한 형식의 `X-Request-Id` → `traceparent` 의 trace-id → 새 값 순으로 고른다. 게이트웨이를 거친
요청은 게이트웨이와 하류 서비스가 같은 ID를 찍는다. userId(`userId`)는 `configuration:security` 의 신원 필터가 넣는다.

로그 줄에 ID를 붙이려면 서비스 설정에 다음을 둔다(끝의 ` ` 공백을 지우지 말 것):

```properties
logging.pattern.correlation=[%X{requestId:-} u=%X{userId:-}] 
```
