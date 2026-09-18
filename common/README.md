# common

순수 Java 공통 코드. **의존성이 없다** — Spring·JPA·Jackson 어느 것도 안 된다. 그래서 도메인 계층이
import 해도 되는 유일한 공유 코드다(`build.gradle.kts` 에 의존성이 비어 있어 컴파일이 이 규칙을 강제한다).

- `ApiResponse`: 성공·실패 응답 envelope
- `DomainException` / `ErrorStatus`: 도메인이 제공할 오류 정보
- `error-response.schema.json`: 실패 응답의 JSON 구조

`code`는 클라이언트가 분기할 안정적인 식별자이며 대문자 `SNAKE_CASE`로 작성한다.
`message`는 사용자에게 표시할 수 있는 문장이다. 데이터베이스 주소, 토큰, stack trace 같은
내부 상세는 포함하지 않는다. 내부 상세는 예외의 `getMessage()`에 두고 서버 로그에만 남긴다.

기술 의존이 있는 공통 코드는 여기가 아니라 다른 모듈로 간다.

| 무엇 | 어디 | 붙는 방식 |
| --- | --- | --- |
| 응답 봉투·에러 코드·도메인 예외 | `common` | import |
| 예외 핸들러 부모 | `configuration:web` | 상속. webmvc 스타터가 따라온다 |
| BaseEntity, JPA 감사 | `configuration:persistence` | 자동 설정. data-jpa 스타터가 따라온다 |
| 인증 필터·토큰 검증 | `configuration:security` | 컴포넌트 스캔(서비스의 `scanBasePackages`) — 자동 설정 전환은 다음 작업 |
| Kafka 설정 | `configuration:kafka` | 자동 설정 |

서비스별 업무 예외와 오류 정책은 각 서비스가 소유한다.
