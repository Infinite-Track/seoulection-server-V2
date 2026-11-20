<!--
Sync Impact Report — 2026-08-31
=====================================================================
Version change: 1.1.0 → 2.0.0 (MAJOR)

Bump rationale:
  - 원칙 II의 금지 조항("MVP 단계에서 멀티 모듈 금지")을 **재정의**했다. 기존 산출물이 지키던
    금지선이 제거되었으므로 하위 호환이 깨진다 → MAJOR.
  - 계기: specs/006-gateway-msa-split(게이트웨이 기반 서비스 분리). 그 명세는 멀티 배포 단위를
    요구하므로 구 원칙 II 아래에서는 구조적으로 구현 불가능했다.
  - 전제의 소멸: 씨앗 기능("셀카 1장 → 피부 리포트")이 완료됐고 도메인 패키지 9개(223 파일),
    운영 배포·관측 스택·A/B 실험이 가동 중이다. "MVP 단계"라는 전제가 더 이상 사실이 아니다.

Modified sections:
  - 원칙 II: "씨앗 기능 집중 · YAGNI" → "YAGNI · 복잡도는 근거를 요구한다"
      · 삭제: "지금은 피부 분석 하나에만 집중한다", "MVP 단계에서 멀티 모듈 금지"
      · 유지: YAGNI(추측 기반 선반영 금지), "지금 필요한가" 게이트, 유튜버매칭/구매연결 보류
      · 추가: 모듈·배포 단위 증가는 금지가 아니라 **입증 책임**(명세/계획에 근거 기재)
      → 금지를 입증 책임으로 바꾼 것이며 YAGNI는 완화되지 않았다.

Added sections: 없음
Removed sections: 없음

Templates:
  - .specify/templates/plan-template.md   ✅ 변경 불필요
      ("Constitution Check" 게이트가 원칙을 하드코딩하지 않고 이 파일을 참조한다)
  - .specify/templates/spec-template.md   ✅ 변경 불필요
  - .specify/templates/tasks-template.md  ✅ 변경 불필요

Runtime guidance:
  - .claude/rules/spring.md ✅ updated — "단일 모듈 + 도메인 중심 패키지. 멀티 모듈 금지(MVP 단계)"가
    구 원칙 II의 하위 규칙이었으므로 함께 갱신(원칙이 상위, 규칙이 하위 — Governance 조항).
  - CLAUDE.md ⚠️ 미갱신 — "MVP" 표현은 없으나 단일 `api-server` 전제의 빌드·실행 절차가 남아 있다.
    서비스 분리가 실제로 진행되는 시점(006 구현)에 갱신한다.
  - specs/001~005 ✅ 영향 없음 — 완료된 작업의 기록이며, 당시 단일 모듈이었다는 서술은
    그 시점의 사실이라 개정으로 거짓이 되지 않는다.

Deferred TODOs:
  - CLAUDE.md의 빌드·실행·배포 절이 서비스 분리 후 다시 쓰여야 한다(006 구현 시점).
=====================================================================
-->

# Seoulection Constitution

> 이 문서는 Seoulection 백엔드의 **최상위 원칙**이다. spec-kit의 모든 산출물
> (`spec` → `plan` → `tasks` → `implement`)과 모든 코드 변경은 이 원칙을 준수해야 한다.
> 구체적인 "어떻게"(문법·버전 함정·계층 규칙)는 `.claude/rules/*`가 **단일 출처(source of truth)**이며,
> 본 문서는 그것들이 왜 존재하는지와 타협 불가능한 경계를 정의한다. 충돌 시 본 문서가 우선한다.

## 프로젝트 정의

**Seoulection** — 셀카 기반 피부 분석으로 시작하는 K-뷰티 개인화 큐레이션 백엔드 (Spring Boot 4).
현재 씨앗 기능(Seed Feature)은 **"셀카 1장 → 피부 리포트 받기"** 하나다.

**분석은 식별된 주체를 요구한다.** 저장·소유권 검사·호출 한도가 모두 주체 식별자에 걸리므로,
분석 요청에는 **그 결과의 주인을 가리키는 식별자가 반드시 있어야** 한다. 그 주체는 가입을 마친
정식 사용자일 수도 있고, 아직 가입하지 않은 **임시 신원(게스트)**일 수도 있다.
**식별자 없는 완전 익명 분석은 금지한다** — 소유권을 검사할 수 없고(남의 결과를 읽는 경로가 열린다)
호출 한도를 걸 수 없다(원칙 VI 위반).

**미가입 주체의 데이터는 영구 보관이 기본이 아니다.** 수명이 유한할 수 있으며, 그 수명은
신원의 수명과 어긋나지 않아야 한다(신원은 유효한데 데이터가 없는 구간은 결함이다).
가입은 그 데이터를 정식 소유로 넘기는 지점이며, 인계는 전부 성공하거나 전부 실패해야 한다.

## Core Principles

### I. 먼저 설명, 그다음 실행 (NON-NEGOTIABLE)

의미 있는 변경·비가역적 작업·방식이 갈리는 결정을 하기 **전에** 다음을 먼저 말로 꺼낸다:
(1) 이 방식이 안는 위험(부작용·깨질 곳·빠뜨리기 쉬운 검증), (2) 더 나은 대안과 트레이드오프.
그 뒤에 방향을 정하고 실행하며, 선택이 갈리면 사용자에게 먼저 묻는다.
spec-kit 흐름에서는 `/speckit-plan`이 이 원칙의 구현이다 — **계획 승인 없이 `/speckit-implement`로 넘어가지 않는다.**
단순 읽기/검색·검증성 명령(`./gradlew test`, `git diff`)·사소한 후속 편집은 이 원칙에서 제외한다.

### II. YAGNI · 복잡도는 근거를 요구한다

**추측으로 짓지 않는다.** 지금 필요하지 않은 추상화·인프라·확장 지점을 미리 넣지 않는다.
새 기능 명세는 "지금 이것이 필요한가"를 먼저 통과해야 한다. 필요 없으면 명세하지 않는다.
유튜버매칭/구매연결은 여전히 이후 도메인이다.

**모듈·배포 단위를 늘리는 것은 그 자체로 복잡도다.** 금지하지는 않되, 늘릴 때는 명세나 계획에
**무엇이 그것을 요구하는지**를 적어야 한다. 근거 없이 "나중에 필요할 테니"로 나누는 것은 이 원칙 위반이다.
근거가 있다면 나누는 것이 옳다 — 이 조항은 분할을 막는 장치가 아니라 **근거 없는 분할을 막는 장치**다.

> **개정 이력(v2.0.0):** 이전 판은 "MVP 단계에서 멀티 모듈 금지"를 무조건 금지로 두었다.
> 씨앗 기능이 완료되고 도메인 9개·운영 배포·관측·A/B 실험이 가동되면서 "MVP 단계"라는 전제가
> 사실이 아니게 되었고, 그 조항이 `specs/006-gateway-msa-split`을 구조적으로 불가능하게 만들었다.
> 금지를 **입증 책임**으로 바꾼 것이 이번 개정이다. YAGNI 자체는 완화되지 않았다.

### III. 테스트 통과는 커밋의 전제 (NON-NEGOTIABLE)

`./gradlew test` 통과는 모든 커밋의 전제 조건이다. 깨졌으면 **깨졌다고 그대로 보고**하고, 초록색을 가장하지 않는다.
동작이 바뀌는 변경은 테스트만 믿지 말고 `./gradlew bootRun` + curl로 실제 응답까지 확인한다.
검증 규칙의 상세는 `.claude/rules/test.md`를 따른다(의존 없는 실제 구현은 모킹 말고 `@Import`, 구조/개수/타입 위주 검증).

### IV. 도메인 중심 4계층 아키텍처 · 의존은 안쪽으로

도메인 우선 패키지(`skin`/`user`/…) 아래 4계층으로 나눈다: `presentation → application → domain`,
`infrastructure → (application·domain)`. **domain은 어떤 기술도 어떤 계층도 import하지 않는 중심**이다.
엔티티는 2겹(순수 `domain.entity` / 영속 `*JpaEntity`·`*Document`)으로 분리하고 변환은 경계(`*RepositoryImpl`)에서 한다.
`controller`/`service`를 최상위로 두는 기술-계층 우선 구조는 금지. 상세·예외는 `.claude/rules/spring.md`.

### V. 외부 의존은 포트 뒤로 · 응답은 일관되게

외부 API/분석기는 `application`의 포트(인터페이스)로 정의하고 구현(어댑터)은 `infrastructure`에 둔다
(예: `SkinAnalyzer` ← `MockSkinAnalyzer`/`AiLabToolsSkinAnalyzer`). 실제 API 연동은 새 어댑터 추가 + 빈 교체로 끝난다.
모든 HTTP 응답은 `ApiResponse<T>`로 감싸고, 예외는 컨트롤러에서 잡지 않고 `GlobalExceptionHandler`에 위임한다.
분석 입력은 `byte[]`로 추상화된 경계를 깨지 않는다(업로드 방식이 바뀌어도 도메인 불변).

### VI. 유료 외부 호출은 신원 기준 한도 뒤로 (NON-NEGOTIABLE)

**과금이 발생하는 외부 호출 경로에는 주체 식별자 기준의 호출 한도가 반드시 있어야 한다.**
"인증이 걸려 있으니 안전하다"는 틀렸다 — 로그인 사용자도 무제한으로 부를 수 있으면 그 자체가 과금 구멍이다.

- 한도는 **호출 경로 자체**에 건다. 신원 발급 경로에만 걸면 신원 하나로 무제한이 된다.
  신원을 자유롭게 발급할 수 있는 구조라면 **발급 한도와 호출 한도를 한 쌍으로** 두어야 하며,
  실질 상한은 그 곱이다.
- 증가·만료·잔여 시간 계산은 **원자적**이어야 한다. 나눠 실행하면 중간 실패로 영구 차단되거나
  동시 요청이 상한을 넘겨 통과한다.
- 판정에 실패하면(한도 저장소 장애 등) **fail-closed**다. 통과시키면 장애가 곧 과금 사고다.
- 한도 초과 응답에는 **다시 시도할 수 있는 시점**을 반드시 포함한다. 없으면 클라이언트는 재시도 폭풍을 만든다.
- **동시성 테스트 없이는 검증된 것이 아니다.** 순차 호출만 보면 결함 있는 구현도 통과한다.

근거와 구현 함정(원자성·창(window) 기준·IP의 한계 등)은 `.claude/rules/likely-mistakes.md` #16g가 단일 출처다.

## 기술 스택 · 제약 (Spring Boot 4)

- **스택 고정:** Java 17, Spring Boot 4.1.x, Gradle(Kotlin DSL). DTO는 `record`, 분류는 `enum`, 불변 지향(`.claude/rules/java.md`).
- **Boot 4는 3.x와 다르다 — 기억으로 쓰지 말 것.** 검증된 함정은 `.claude/rules/likely-mistakes.md`가 최우선 출처이며
  코드 작성 전 반드시 확인한다: `@MockitoBean`(≠`@MockBean`), `jakarta.*` 검증, `-webmvc` 스타터,
  `tools.jackson.databind.ObjectMapper`, `CONTENT_TOO_LARGE`, Testcontainers 2.0 등.
- **시크릿은 코드/`application.properties`에 박지 않는다.** 키는 환경변수로 주입, 실제 키 파일은 `.gitignore`,
  커밋 전 `git diff`로 키 문자열 부재를 확인한다.

## 개발 워크플로우 · 품질 게이트

- **spec-kit 파이프라인을 기본 흐름으로 삼는다:** `/speckit-specify`(무엇) → `/speckit-clarify`(모호 해소, 선택)
  → `/speckit-plan`(어떻게, 원칙 I의 승인 지점) → `/speckit-tasks` → `/speckit-implement` → `/speckit-analyze`/`/speckit-converge`(검증).
- **코드 작성 전** 해당 영역의 `.claude/rules/*`를 읽고 따른다. `likely-mistakes.md`는 매 세션 자동 주입된다.
- **작업·디버깅 후 기록을 남긴다:** 의미 있는 작업 → `.dev/task-logs/YYYY-MM-DD.md`,
  새로 겪은 함정 → `.dev/learnings/*` + `likely-mistakes.md`에 한 줄.
- 셀프 리뷰는 `.claude/skills/review.md`, 커밋은 `.claude/skills/commit.md` 절차를 따른다.

## Governance

- 본 constitution은 다른 관행에 우선한다. spec-kit 산출물과 코드 리뷰는 이 원칙 준수 여부를 확인해야 하며,
  원칙을 벗어나는 복잡도는 그 근거를 명세/계획에 명시적으로 정당화해야 한다.
- 개정은 이 파일을 수정하고 아래 버전·일자를 갱신하는 것으로 한다. 원칙의 추가/삭제/재정의는 MINOR 이상,
  오타·문구 다듬기는 PATCH. NON-NEGOTIABLE 원칙의 완화는 사용자 승인이 있어야 한다.
- 구체 규칙(`.claude/rules/*`)과 본 문서가 어긋나면 본 문서를 기준으로 규칙을 고친다(원칙이 상위, 규칙이 하위).

**Version**: 2.0.0 | **Ratified**: 2026-07-03 | **Last Amended**: 2026-08-31
