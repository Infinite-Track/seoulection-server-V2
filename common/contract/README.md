# Common contract

서비스 간에 공유하는 HTTP 오류 계약만 담는다. Spring MVC, JPA, Security에는 의존하지 않는다.

- `ApiResponse`: 성공·실패 응답 envelope
- `DomainException` / `ErrorStatus`: 도메인이 제공할 오류 정보
- `error-response.schema.json`: 실패 응답의 JSON 구조

`code`는 클라이언트가 분기할 안정적인 식별자이며 대문자 `SNAKE_CASE`로 작성한다.
`message`는 사용자에게 표시할 수 있는 문장이다. 데이터베이스 주소, 토큰, stack trace 같은
내부 상세는 포함하지 않는다. 내부 상세는 예외의 `getMessage()`에 두고 서버 로그에만 남긴다.
HTTP 상태 매핑과 웹 프레임워크 처리는 `common:web`이 담당한다. 서비스별 업무 예외와
오류 정책은 각 서비스가 소유한다.
