---
name: skin-feature-build
description: Seoulection 백엔드 기능을 에이전트 팀으로 구현한다. spec-kit이 만든 specs/{feature}/tasks.md의 태스크를 분석→구현→테스트→리뷰 파이프라인으로 처리할 때 사용하라. "tasks.md 구현해줘", "T012 작업해줘", "피부 분석 기능 마저 만들어줘", "US1 진행해줘", "백엔드 팀으로 돌려줘" 같은 요청에 반드시 트리거된다. 후속 요청에도 사용하라 — "다시 실행", "재실행", "이어서", "업데이트", "수정", "보완", "리뷰 반영해서 다시", "T007만 다시", "이전 결과 기반으로", "결과 개선". 단일 파일을 고치는 단순 요청이나 코드 질문에는 팀을 띄우지 말고 직접 답하라.
---

# skin-feature-build — 오케스트레이터

Seoulection 백엔드 기능 구현을 4명 에이전트 팀으로 조율한다.
**실행 모드: 에이전트 팀** (파이프라인 + 생성-검증 패턴).

## 경계 — spec-kit과 무엇을 나누는가

spec-kit이 "**무엇을**"(spec → plan → tasks), 이 하네스가 "**누가**"(에이전트 팀)를 담당한다.
경계는 파일 단위로 갈린다. **"무엇을 만들지 정하는 문서"는 못 쓰고, "발견한 사실을 적는 문서"는 쓴다.**

| 파일 | 하네스의 권한 | 이유 |
|---|---|---|
| `specs/*/spec.md`, `plan.md`, `tasks.md` | **읽기 전용. 절대 수정 금지.** | 무엇을 만들지는 spec-kit의 결정권이다 |
| `specs/*/research.md`, `contracts/` | 읽기 + **쓰기 허용** | 실행 중 발견한 사실(실 API 응답, 에러코드, 계약 노트)을 적는 곳 |
| `specs/*/quickstart.md`, `data-model.md` | 읽기 전용 | 검증 시나리오·모델 참조용 |
| `.claude/skills/speckit-*/` | 손대지 않는다 | — |

`tasks.md`가 요구하는 기록 태스크는 이 예외 안에서 수행된다:
**T004·T005**(실 응답·극성 판정 → `research.md` R1), **T006**(에러코드 매핑 → `research.md` R2),
**T021**(사전검사 계약 노트 → `contracts/skin-analyze.md`).

spec/plan/tasks를 고쳐야 하는 상황이면 **멈추고** 사용자에게 `/speckit-*` 스킬을 권한다.
이 경계를 넘으면 두 시스템이 같은 파일을 두고 싸운다.

## 팀이 읽어야 하는 spec 문서

`tasks.md`만으로는 태스크를 수행할 수 없다. 태스크가 다른 문서를 전제한다.

| 문서 | 읽는 이 | 왜 |
|---|---|---|
| `tasks.md` | task-analyst | 실행 순서·블로커 판정 |
| `contracts/skin-analyze.md`, `contracts/auth.md` | backend-builder, code-reviewer | 응답 스키마 정합(T009·T014). 이게 없으면 무엇에 맞출지 모른다 |
| `research.md` | backend-builder | R1(극성)·R2(에러코드)·R3(CORS) 확정 결정 |
| `quickstart.md` | test-runner | 시나리오 A~F 수동 검증(T022) |
| `data-model.md`, `spec.md` | 필요 시 | 모델·사용자 스토리 참조 |

## Phase 0: 컨텍스트 확인 (팀을 띄우기 전에)

**1. 실행 모드 판별**

| 상태 | 모드 |
|---|---|
| `_workspace/` 없음 | **초기 실행** — Phase 1부터 |
| `_workspace/` 있음 + 사용자가 부분 수정 요청("T007만 다시") | **부분 재실행** — 해당 에이전트만 재호출 |
| `_workspace/` 있음 + 새 입력 제공 | **새 실행** — 기존 `_workspace/`를 `_workspace_prev/`로 이동 후 시작 |

**2. 블로커 선검사 — 여기서 막히면 팀을 띄우지 마라**

팀을 스폰하는 비용은 크다. 막힌 채로 4명을 돌리면 토큰만 태운다. 먼저 확인한다:

- `AILABTOOLS_API_KEY` 환경변수가 있는가? 없으면 `tasks.md`의 **T004(실 응답 확보)가 막히고,
  T005·T006과 US1·US2 대부분이 연쇄로 막힌다.** 이 경우 착수 가능한 태스크(T001·T003·T007 등)만
  범위로 좁혀 사용자에게 확인받는다.
- `docker compose ps`로 Postgres·Mongo가 떠 있는가? 없으면 리포지토리 통합 테스트가 막힌다.
  `docker compose up -d --wait`를 먼저 제안한다.
- 착수 가능한 태스크가 **하나도 없으면 팀을 만들지 않고 사용자에게 보고하고 종료한다.**

**3. 베이스라인 확인**

`./gradlew test`가 지금 초록인지 확인한다. 빨간 상태에서 시작하면 회귀를 구분할 수 없다.

## Phase 1: 팀 구성

`TeamCreate`는 이 빌드에 **없다.** 서브에이전트 패턴으로 `Agent` 도구를 직접 호출한다.
모든 호출에 **`model: "opus"`** 를 명시한다.

**`subagent_type`에는 에이전트 이름을 그대로 넘긴다.** 빌트인 타입 이름(`Explore`/`Plan`/`general-purpose`)을
넘기면 `.claude/agents/`의 정의가 **아예 읽히지 않고** 빌트인 에이전트가 뜬다.

| 에이전트 | `Agent` 호출 | 담당 |
|---|---|---|
| `task-analyst` | `subagent_type: "task-analyst"` | tasks.md 읽기, 실행 순서·블로커 판정 |
| `backend-builder` | `subagent_type: "backend-builder"` | 4계층 규칙 지켜 구현 |
| `test-runner` | `subagent_type: "test-runner"` | `./gradlew test`, 실패 원문 보고 |
| `code-reviewer` | `subagent_type: "code-reviewer"` | 규칙 위반·계약 정합 검토 |

정의는 `.claude/agents/{name}.md`에 있다. `backend-builder`와 `code-reviewer`는 `boot4-code-change` 스킬을 공유한다.

**리뷰어가 스스로 고치면 리뷰가 아니다.** 그래서 `code-reviewer`·`task-analyst`·`test-runner` 정의에는
`tools: Read, Grep, Glob, Bash`로 `Edit`/`Write`를 뺐다.
⚠️ 이 제한이 실제로 걸렸는지는 **재시작 후 확인해야 한다**(2026-07-10 시점 미검증).
안 걸렸다면 "고치지 않는다"는 문장일 뿐이므로, 리뷰어의 산출물에 파일 수정이 섞이지 않았는지 리더가 `git status`로 확인한다.

## Phase 2: 파이프라인 실행

`TaskCreate`로 의존 관계를 걸어 작업을 할당하고, 팀원들은 `SendMessage`로 자체 조율한다.

```
task-analyst ──계획──> backend-builder ──구현완료──> test-runner
                            ^                            │
                            │                          초록
                        수정 요구                         v
                            └──────반려──────────── code-reviewer ──통과──> 리더
```

**한 번에 한 태스크.** `backend-builder`가 태스크 하나를 끝내면 `test-runner`에게 넘기고,
초록이면 `code-reviewer`로, 통과하면 다음 태스크로. 여러 태스크를 몰아서 구현한 뒤 한꺼번에
검증하면 어느 변경이 무엇을 깼는지 모른다.

`task-analyst`가 `[P]`로 표시한 태스크는 서로 다른 파일을 건드릴 때만 병렬로 돌린다.

## Phase 3: 데이터 전달

**태스크 기반**(조율) + **파일 기반**(산출물) + **메시지 기반**(실시간 소통)을 함께 쓴다.

중간 산출물은 `_workspace/`에 `{phase}_{agent}_{artifact}.md`로 남긴다:

| 파일 | 쓰는 이 | 읽는 이 |
|---|---|---|
| `_workspace/01_task-analyst_plan.md` | task-analyst | backend-builder |
| `_workspace/02_backend-builder_changes.md` | backend-builder | test-runner, code-reviewer |
| `_workspace/03_test-runner_results.md` | test-runner | backend-builder, code-reviewer |
| `_workspace/04_code-reviewer_review.md` | code-reviewer | backend-builder, 리더 |

`_workspace/`는 지우지 않는다. 사후 검증과 감사 추적에 쓴다.

## Phase 4: 에러 핸들링

| 상황 | 처리 |
|---|---|
| 테스트 빨강 | `backend-builder`에게 반환. **테스트를 고쳐 통과시키지 않는다** — 프로덕션 코드를 고친다 |
| 컴파일 실패 | 테스트 실패가 아니라 컴파일 실패로 분류. 즉시 builder에게 반환 |
| Docker 미기동 | 테스트 실패로 오분류하지 않는다. "인프라 미기동"으로 보고 |
| 계획과 코드 불일치 | builder가 추측으로 만들지 않는다. `task-analyst`에게 계획 갱신 요청 |
| 같은 실패 2회 | 재시도를 멈춘다. 원인을 적어 리더에게 보고하고 해당 태스크 없이 진행, **보고서에 누락을 명시** |
| 리뷰어 판단 애매 | 반려하지 말고 "확인 필요"로 리더에게 올린다 |
| 블로커(API 키 등) | 팀을 띄우지 않는다. Phase 0에서 걸러진다 |

**1회 재시도 후 재실패 시 해당 결과 없이 진행하되, 최종 보고서에 무엇이 빠졌는지 반드시 적는다.**
조용히 넘어가면 사용자가 완성된 줄 안다.

## Phase 5: 종료

1. `code-reviewer` 통과 + `test-runner` 초록을 확인한다. 둘 중 하나라도 아니면 **완료라고 말하지 않는다.**
2. 변경 요약을 사용자에게 보고한다 — 무엇을 했고, 무엇이 빠졌고, 왜 빠졌는지.
3. `.dev/task-logs/YYYY-MM-DD.md`에 작업 로그를 남긴다.
4. 하네스 자체를 고쳤다면 그 변경 이력도 같은 파일에 적는다. **CLAUDE.md에는 적지 않는다**(짧게 유지).
5. 팀을 정리한다.
6. 사용자에게 피드백을 청한다: "결과에서 개선할 부분이 있나요? 팀 구성이나 순서를 바꾸고 싶은 점은요?"
   강요하지 않되 기회는 반드시 준다.

## 테스트 시나리오

**정상 흐름**
> "T007 WebCorsConfig 만들어줘"
1. Phase 0: `_workspace/` 없음 → 초기 실행. T007은 API 키 불필요 → 블로커 없음. `./gradlew test` 초록 확인.
2. `task-analyst`: T007은 T001(properties에 `app.cors.allowed-origins` 추가) 선행 필요라고 판정 → 계획서에 T001→T007 순.
3. `backend-builder`: T001 구현 → `test-runner` 초록 → T007 구현(`WebMvcConfigurer`, `allowCredentials=true`, 와일드카드 금지).
4. `test-runner`: `./gradlew test` 초록.
5. `code-reviewer`: `common` 패키지 배치 적절, 시크릿 없음 → 통과.
6. 리더가 요약 보고 + task-log 기록 + 팀 정리.

**에러 흐름**
> "US1 전부 구현해줘" (`AILABTOOLS_API_KEY` 없음)
1. Phase 0 블로커 선검사: 키 없음 → T004 차단, T005·T006·US1 대부분 연쇄 차단 감지.
2. **팀을 만들지 않는다.** 사용자에게 보고: "US1은 T004(실 응답 확보)에 막혀 있고 키가 없습니다.
   지금 가능한 건 T001·T003·T007입니다. 이것만 진행할까요, 아니면 키를 넣고 다시 부를까요?"
3. 사용자가 "T001·T007만"이라고 답하면 그 범위로 좁혀 정상 흐름 진입.
4. 사용자가 답하지 않으면 아무것도 만들지 않고 종료한다. 막힌 채로 코드를 쓰는 것보다 멈추는 게 낫다.
