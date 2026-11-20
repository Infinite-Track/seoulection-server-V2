# CLAUDE.md — Seoulection

진입점. **짧게 유지한다** — 상세는 아래 포인터로. `likely-mistakes.md`에 있는 함정은 여기 안 적는다(그쪽도 자동 주입된다).

## 무엇을 만들고 있나

셀카 기반 피부 분석으로 시작하는 K-뷰티 큐레이션 백엔드. 씨앗 기능은 **"셀카(정면 1장 또는 정면+좌·우 3장) → 피부 리포트"** 하나이고
**지금은 피부 분석에만 집중**한다(유튜버매칭·구매연결은 이후).
🔴 분석은 **식별된 주체 필수** — 게스트라도 결과의 주인을 가리키는 식별자가 있어야 한다.
**완전 익명 분석은 금지**(소유권 검사·호출 한도를 걸 수 없다).

## 실행 전 원칙 — 먼저 설명, 그다음 실행

코드/명령 **전에** ①이 방식의 문제점(부작용·깨질 곳·비가역성) ②대안과 트레이드오프를 말로 꺼낸 뒤 진행한다.
선택이 갈리면 먼저 묻는다. **"일단 짜고 보기" 금지.**
단, 읽기·검색·검증성 명령(`./gradlew test`, `git diff`)·사소한 후속 편집은 설명 없이 바로 해도 된다.

## 어디에 무엇이 있나

| 위치 | 용도 |
|---|---|
| `.claude/rules/` | `likely-mistakes.md`(검증된 함정·최우선) · `java.md` · `spring.md` · `test.md` — **코드 작성 전에 읽는다** |
| `.claude/skills/` | `commit` · `pr` · `review` · `boot4-code-change` · `skin-feature-build` · `speckit-*` |
| `.dev/task-logs/YYYY-MM-DD.md` | 작업 로그. **의미 있는 작업을 끝낼 때마다 기록** |
| `.dev/learnings/` | 디버깅으로 알아낸 함정 |
| `.dev/runbook-deploy.md` | 배포·HTTPS·관측·롤백. **운영을 건드리기 전에 반드시** |

## 구조

```
seoulection/                # Gradle 빌드 루트 = 저장소 루트. 🔴 cd api-server && ./gradlew 금지
├── common/                 # 배포 안 됨. web/ security/ persistence/ experiment/
├── services/               # gateway(유일한 외부 진입점) · identity-service(토큰 발급자) · notification-service
└── api-server/             # skin·survey·product·like·recommendation 한 덩어리
```

- `./gradlew test`(전체) · `./gradlew :api-server:test`(하나). 프론트는 **별도 저장소**(`seoulection-web`).
- ⚠️ **`platform/`은 `common/`으로 개명됐다**(2026-09-03). 옛 이름으로 grep하면 안 나온다.
- 🔴 **`common → services` 방향 의존 금지.** 라이브러리가 앱을 아는 셈이다.
- 🔴 **`common/security`의 빈은 조건 없는 `@Component` 금지** — 그 의존이 없는 서비스가 스캔하다 죽는다.
  `@ConditionalOnProperty(app.auth.mode)`로 가린다. 모드는 **토큰**(gateway·identity) / **헤더**(skin·product·notification·recommendation).
- 패키지 구조가 **서비스마다 다르다**: gateway·identity·notification = 헥사고날+유스케이스(`adapter`/`application.port.in·out`/`domain`),
  skin·product·api-server = 4계층(presentation/application/domain/infrastructure). 상세 `.claude/rules/spring.md`.
  identity 모듈은 `identity-auth` ← `identity-core`(bootJar), notification 은 `notification-core` ← `notification-admin`.

## 띄우기

```bash
docker compose -f docker-compose-local.yml up -d --build --wait   # 루트 .env 에 JWT_SECRET·SERVICE_API_KEY 필요
```

- **기본 compose 파일은 없다. 항상 `-f`로 명시**: `-local`(풀스택, 전부 build) / `-prod`(GHCR pull).
  🔴 두 파일의 서비스 목록이 다르다 — **gateway·identity·skin·product·notification은 로컬에만, api-server는 운영에만 있다**
  (api-server는 2026-09-14 로컬 compose에서 뺐다). "로컬에서 됐으니 배포된다"가 성립 안 한다.
- 🔴 **`--build`를 빼지 말 것** — 옛 게이트웨이 이미지가 뜨면 신원 헤더를 안 붙여 header 모드 서비스가 **전부 401**이다.
- 포트(호스트 기준): **gateway 8184** · admin 8181 · postgres 5543 · redis 6680 · mongo 27018 ·
  (127.0.0.1 전용) identity 8183 · product 8185 · skin 8186 · notification 8187 · recommendation 8100. 컨테이너끼리는 컨테이너 포트로
  (gateway 8084 · identity 8083 · product/skin/notification 8080 …). 정답은 `docker-compose-local.yml`.
  🔴 header 모드 서비스 포트를 **0.0.0.0으로 열지 말 것** — 게이트웨이를 우회하면 신원 헤더 한 줄로 아무 계정이나 가장한다.
- 서비스 간 내부 API(`/internal/**`)는 `X-Service-Key`(루트 `.env`의 `SERVICE_API_KEY`) 필수 — identity·product·skin이 `ServiceKeyFilter`(common/security)로 경로째 잠근다(컨트롤러에 키 검사를 복사하지 말 것).
- Postgres DB는 **`<주인>-db`**(identity-db·product-db·skin-db·recommendation-db·notification-db), 테이블은 각 서비스 Flyway.
  **admin은 DB가 없다** — 기존 데이터를 고치는 백오피스라 product-db에 소비자로 붙는다. 볼륨은 `local-*-v3`.
- 🔴 **`JWT_SECRET`은 한 번 만들어 고정한다.** 값이 바뀌면 **기존 토큰이 전부 401**이 되고(`Invalid signature`가
  유일한 단서) refresh로도 복구가 안 된다. gateway·identity가 **같은 값**이어야 한다.
- 🔴 `identity-service`가 함께 떠 있어야 한다 — skin의 `RestConsentGate`가 fail-closed라 없으면 **피부 분석이 전부 거부**된다.

## 인증 · 401

액세스 30분(Bearer) / 리프레시 2주(Redis 회전), 로그아웃 시 블랙리스트로 즉시 무효화(`specs/002-jwt-auth/`).

- **🔴 api-server에 `/api/v1/auth`·`/users`·`/legal`이 없다** — identity로 갔다. 토큰은 8184(게이트웨이)나 8183에서 받는다.
- **401은 누가 냈는지 응답으로 알 수 없다** — 게이트웨이와 하류의 본문이 바이트 단위로 같다(INV-4).
  사유는 **게이트웨이(또는 identity)의 `NimbusTokenVerifier` 로그**에서 읽는다:
  `Invalid signature`(키가 갈림·재로그인만) / `Jwt expired`(refresh로 복구) / `취소된`(로그아웃) / `옛 세대`(비번변경·승격).
- **게이트웨이가 토큰을 전부 검증한다**(서명·만료·취소·세대 — `common/security` 재사용, Redis 필요). 그 뒤 클라이언트발
  `X-Seoulection-*`를 **지우고** 자기 값을 붙인다(`GatewayIdentityHeaderFilter`). header 모드 서비스는 토큰을 안 본다.
  `Authorization`은 계속 넘긴다 — token 모드인 identity가 그 토큰으로 인증한다. skin→identity 동의 확인은 사용자 토큰이 아니라
  **내부 API + `X-Service-Key`**(`/internal/v1/users/{userId}/consents/skin-analysis`, 2026-09-17).
- ⚠️ 프론트는 `API_SERVER_URL=http://localhost:8184/api/v1`(게이트웨이)을 가리켜야 전 경로가 산다
  (프론트 기본값 8082에는 이제 아무것도 안 떠 있다).

## 현재 위치

> 피부 분석 MVP(Mock) 완료. **진행 중: `specs/006-gateway-msa-split`** — identity·notification·gateway가
> 분리됐고 **로컬에서만 돈다**(운영은 아직 api-server 하나). 2026-09-14: header 모드 전환(T038n·o·p) 완료,
> api-server를 로컬 compose에서 제거, Postgres를 주인별 DB로 분리.
> 남은 굵은 것: **T023 게이트웨이의 8082 승계**(되어야 프론트 무수정) · 운영 배포 경로 · 저장소 분리(T039~T044).
> **다음 할 일·이력·근거는 최신 `.dev/task-logs/` 참조.**

## 하네스

백엔드 기능 구현·태스크 진행 요청이면 **`skin-feature-build` 스킬**을 쓴다. 단순 질문은 직접 답한다.

## 자동 주입

@.claude/rules/likely-mistakes.md
