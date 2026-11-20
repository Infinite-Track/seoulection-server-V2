# 테스트 규칙

## 기본
- 변경 후 **`./gradlew test` 통과는 커밋의 전제 조건.** 깨졌으면 깨졌다고 그대로 보고.
- 동작이 바뀌는 변경이면 테스트만 믿지 말고 `./gradlew bootRun` + curl로 실제 응답까지 확인.

## 웹 계층 테스트 — `@WebMvcTest`
- 컨트롤러 단위는 `@WebMvcTest(XxxController.class)` 슬라이스로.
- import 경로: `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest` (Boot 4).
- **의존성이 없는 실제 구현은 모킹하지 말고 `@Import`로 주입한다.**
  예: `MockSkinAnalyzer`는 외부 의존이 없으므로 `@Import(MockSkinAnalyzer.class)`로 실제 빈 사용
  → Mockito 스텁 작성 불필요, 실제 응답 형태까지 검증됨.
- `@RestControllerAdvice`(전역 예외 핸들러)는 `@WebMvcTest` 슬라이스가 자동 포함 → 따로 `@Import` 불필요.
  (중복 `@Import` 시 빈 중복 위험)
- 파일 업로드는 `MockMultipartFile` + `multipart(...)` 빌더.

## 무엇을 검증하나
- 성공 경로: 상태코드 + `ApiResponse` 구조(`success`, `data.*`).
- 실패 경로: 잘못된 입력이 올바른 상태코드 + `error.code`로 떨어지는지.
- 핵심 불변식: 예) `topConcerns`는 항상 3개.

## 비결정성 주의
- Mock 분석기는 이미지 바이트로 시드를 만들어 **결정적**이다. 테스트는 이에 의존해도 된다.
  단, 점수 절대값에 과하게 의존하지 말고 구조/개수/타입 위주로 검증.
