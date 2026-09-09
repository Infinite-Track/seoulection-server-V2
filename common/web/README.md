# Common web

`CommonWebExceptionHandler`는 공통 웹 예외 처리의 부모 클래스다. 자체적으로
`@RestControllerAdvice` Bean이 되지 않으므로, 각 실행 애플리케이션이 서비스 advice로
상속해 등록한다.

```java
@RestControllerAdvice
public class ProductExceptionAdvice extends CommonWebExceptionHandler {
    // ProductException 같은 서비스 전용 예외만 추가한다.
}
```

부모 클래스는 요청 검증·JSON 파싱·파라미터 형식·파일 업로드·최종 500과 공통
`DomainException` 변환을 제공한다. 서비스별 advice가 도메인 예외를 우선 처리하고,
상속받은 공통 메서드가 나머지 오류를 처리한다. `common-web`은 계약 타입을
`common-contract`에서 가져오며, 도메인별 예외 클래스를 참조하지 않는다.
