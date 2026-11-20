---
name: boot4-code-change
description: Seoulection 저장소의 Spring Boot 4 코드를 안전하게 변경하는 절차. Java/Spring 파일을 만들거나 고칠 때, 4계층(presentation/application/domain/infrastructure) 어디에 둘지 정할 때, 컨트롤러·서비스·엔티티·리포지토리·DTO를 추가할 때, @Valid나 외부 API 연동을 붙일 때, 테스트를 작성할 때 반드시 사용하라. "코드 짜줘", "이 기능 구현해줘", "테스트 추가해줘", "리팩터링", "수정해줘", "다시 구현", "리뷰 반영" 같은 요청에도 적용된다. 단순 파일 읽기나 질문 답변에는 불필요.
---

# Boot 4 코드 변경 절차

이 스킬은 **순서**를 담는다. 규칙 내용 자체는 `.claude/rules/`에 있고, 여기 옮겨 적지 않는다.
사본을 두면 원본이 갱신될 때 조용히 낡고, **낡은 사본이 컨텍스트에 먼저 들어가면 틀린 규칙이 이긴다.**

## 1. 쓰기 전에 규칙을 연다

Spring Boot 4는 3.x와 클래스·패키지가 다르다. **기억으로 쓰면 깨진다.**
`@MockBean`·`starter-web`·`com.fasterxml...ObjectMapper` 같은 3.x 표기는 컴파일 실패나 조용한 오동작이 된다.
정확한 치환표는 규칙 파일에 있다. 외우지 말고 그때그때 연다.

순서대로 읽는다:

1. `.claude/rules/likely-mistakes.md` — **검증된 함정 + Boot 4 치환표.** 당위가 아니라 이 저장소에서 실제로 깨진 기록이다.
2. `.claude/rules/spring.md` — 계층 배치표와 의존 방향
3. `.claude/rules/java.md` — record DTO, enum, 불변성, 예외
4. `.claude/rules/test.md` — 테스트를 건드린다면

건너뛰지 마라. "이 정도는 안다"에서 대부분의 사고가 난다.

## 2. 어느 계층인가를 먼저 정한다

코드를 쓰기 전에 위치를 확정한다. 위치가 틀리면 나중에 통째로 옮겨야 한다.
계층별 배치표와 의존 방향은 `.claude/rules/spring.md`에 있다. 그 표를 보고 다음을 자문한다:

- 이 서비스는 **헥사고날**(gateway·identity·notification)인가 **4계층**(skin·product·api-server)인가? 기존 패키지를 열어 확인한다.
- 헥사고날이면 domain / application.port.in·out·service / adapter.in·out 중 어디인가? 4계층이면 presentation / application / domain / infrastructure 중 어디인가?
- **의존이 안쪽으로만 흐르는가?** 바깥 계층 타입을 안쪽이 import하면 위반이다.
- 내가 지금 웹 타입(`MultipartFile` 등)을 도메인으로 끌고 들어가고 있지 않은가?

가장 자주 나오는 위반 — application이 presentation(또는 adapter) DTO를 import, domain이 JPA/Mongo를 import,
(헥사고날) 컨트롤러가 port.in 대신 service 구현 클래스를 주입.
둘 다 `spring.md`에 근거와 예외(`SkinAnalysisRaw.rawResponse`)가 적혀 있다.

## 3. 함께 고쳐야 하는 짝을 확인한다

어떤 변경은 **반드시 다른 변경을 부른다.** 짝을 빠뜨리면 테스트는 통과하는데 런타임이 샌다.
아래는 "무엇을 확인할지"의 목록이고, 각 항목의 실제 규칙과 코드는 괄호 안 파일에 있다.

- **`@Valid`를 붙였다** → 검증 예외 핸들러가 `GlobalExceptionHandler`에 있는가?
  없으면 검증 실패가 400이 아니라 **500으로 샌다**. (`likely-mistakes.md` #2 — 핸들러 코드 있음)
- **외부 API를 붙였다** → 포트는 application, 구현은 infrastructure에 두었는가? (`spring.md`)
- **시크릿이 필요하다** → 환경변수 placeholder만 두고, `git diff`에 키 문자열이 없는가? (`likely-mistakes.md` #5)
- **외부 응답 원본을 보존해야 한다** → DTO에 매핑하면 모르는 필드가 버려진다. (`likely-mistakes.md` #10)
- **새 응답을 만들었다** → `ApiResponse<T>`로 감쌌는가? 예외를 컨트롤러에서 잡지 않았는가? (`spring.md`)
- **테스트를 추가한다** → 슬라이스 선택과 모킹 방침을 확인했는가? (`test.md`, `likely-mistakes.md` #1·#8·#9)

## 4. 검증한다

```bash
./gradlew test        # 커밋의 전제 조건. 깨졌으면 깨졌다고 그대로 보고한다.
```

동작이 바뀌는 변경이면 테스트만 믿지 않는다 (`test.md`):

```bash
docker compose up -d --wait
./gradlew bootRun
curl -F "image=@selfie.jpg;type=image/jpeg" http://localhost:8080/api/v1/skin/analyze
```

리포지토리 통합 테스트는 Docker가 떠 있어야 한다. 안 떠 있으면 그건 **테스트 실패가 아니라 인프라 미기동**이다.

**테스트를 고쳐서 초록을 만들지 마라.** 단언을 약화시키거나 `@Disabled`를 붙이는 것은 규칙 위반이다.
프로덕션 코드를 고친다. 테스트가 틀렸다고 판단되면 그 근거를 남기고 리뷰를 받는다.

## 5. 기록한다

의미 있는 변경을 끝냈으면 `.dev/task-logs/YYYY-MM-DD.md`에 남긴다.

**새로 겪은 함정은 `.dev/learnings/`에 쓰고 `.claude/rules/likely-mistakes.md`에 한 줄 추가한다.**
규칙 파일이 유일한 원본이므로, 새 함정은 반드시 거기로 들어가야 한다. 그래야 다음 사람이 같은 데서 안 넘어진다.
