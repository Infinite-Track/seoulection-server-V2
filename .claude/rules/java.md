# Java 17 작성 규칙

## DTO
- **DTO는 `record`로.** 불변·간결. Lombok `@Data` 같은 가변 클래스 쓰지 말 것.
- 중첩 응답 구조는 record 안에 record로 표현 (예: `SkinReportResponse.Score`).
- 외부에 노출되는 필드명 = JSON 키이므로 신중히.

## enum
- 도메인 분류는 enum으로 (예: `SkinType`, `SkinAttribute`).
- 사용자 노출 한글은 `displayName()` 같은 접근자로 enum이 직접 들고 있게 한다.
  로직 곳곳에 한글 문자열을 하드코딩하지 말 것.

## 불변성 · null
- 컬렉션 반환은 `List.of` / `Stream...toList()` 등 불변으로.
- null 대신 의미 있는 기본값 / 빈 컬렉션. DTO 옵셔널 필드는 명시적으로.

## Lombok
- 생성자 주입은 `@RequiredArgsConstructor` + `private final`.
- record에는 Lombok 붙이지 않는다 (불필요/충돌).
- `@Data`, `@Setter` 지양 — 가변 상태를 늘리지 않는다.

## 예외
- 입력 검증 실패는 `IllegalArgumentException`(한글 사용자 메시지) → 전역 핸들러가 400으로 변환.
- 체크 예외(IOException 등)는 의미 있는 런타임 예외로 감싸서 던진다 (예: `UncheckedIOException`).
- 컨트롤러/서비스에서 직접 try/catch 후 응답을 만들지 말 것 → `GlobalExceptionHandler`로 위임.

## 스타일
- 메서드는 한 가지 일만. 컨트롤러의 검증/바이트추출처럼 사적 헬퍼로 분리.
- 한글 주석 OK. "왜"를 적고 "무엇"은 코드로 드러내기.
