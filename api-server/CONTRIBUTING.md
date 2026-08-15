# MySeoulection 개발 컨벤션

## 최초 설정 (clone 후 1회)

```bash
git config core.hooksPath .githooks
```

커밋 메시지 형식이 맞지 않으면 커밋이 자동으로 거부됩니다.

---

## 브랜치 네이밍
브랜치는 Jira Automation으로 생성되며, Jira 이슈 키를 반드시 포함합니다.

```
{타입}/{Jira이슈번호}-{설명}
```

| 타입 | 용도 |
|---|---|
| `feat` | 새 기능 |
| `fix` | 버그 수정 |
| `refactor` | 기능 변경 없는 코드 개선 |
| `test` | 테스트 추가/수정 |
| `chore` | 빌드, 의존성, 설정 |
| `docs` | 문서 |

**예시**
```
feat/SEOUL-12-login-api
fix/SEOUL-34-email-validation
chore/SEOUL-5-postgresql
```

---

## 커밋 메시지

```
{타입}: {제목} [#{Jira이슈번호}]
```

- 제목은 **한글**, 명사형으로 마무리 (`구현`, `수정`, `추가`, `제거`)
- 제목 50자 이내
- 타입은 브랜치 네이밍과 동일

**예시**
```
feat: 로그인 API 구현 [#SEOUL-12]
fix: 이메일 중복 체크 누락 수정 [#SEOUL-34]
refactor: UserService 응답 변환 분리 [#SEOUL-20]
test: AuthController 회원가입 테스트 추가 [#SEOUL-15]
chore: PostgreSQL 의존성 추가 [#SEOUL-5]
```

**본문이 필요한 경우** — "왜" 변경했는지 한 줄 추가
```
fix: 로그인 실패 시 500 반환 수정 [#SEOUL-34]

MethodArgumentNotValidException 핸들러 누락으로 인한 오류
```

---

## PR (Pull Request)

- **제목**: 커밋 메시지 형식과 동일
- **베이스 브랜치**: `main`
- **머지 조건**: 팀원 1명 이상 승인
- **머지 방식**: Squash and Merge (Squash merge 커밋 메시지에 [#{Jira이슈번호}] 포함)

**PR 본문 템플릿**
```
## 작업 내용
- 

## 변경 이유

## 테스트 방법

```

---

## Jira 컨벤션

### 이슈 타입

| 타입 | 용도 | 예시 |
|---|---|---|
| **Epic** | 큰 기능 묶음 | 회원 시스템, 피부 분석 |
| **Story** | 사용자 관점 기능 | 사용자가 이메일로 회원가입할 수 있다 |
| **Task** | 기술 작업 | User 엔티티 설계, PostgreSQL 설정 |
| **Bug** | 버그 | 로그인 실패 시 500 반환 |

계층 구조: `Epic → Story / Task / Bug`

### 개발 작업 필드

코드 변경이 필요한 Jira 이슈는 아래 필드를 설정합니다.

| 필드 | 값 | 용도 |
|---|---|---|
| `Development Required` | `Yes` / `No` | GitHub 브랜치/PR이 필요한 작업인지 구분 |
| `Repository` | `seoulection-server` 등 | 브랜치를 생성할 GitHub 저장소 |
| `Work Category` | `feat` / `fix` / `refactor` / `test` / `docs` / `chore` | 브랜치/커밋/PR prefix |
| `Branch Slug` | 예: `login-api` | 브랜치명에 사용할 짧은 영어 kebab-case 설명 |

#### 필드 입력 규칙

- `Development Required = No`
   - GitHub 브랜치를 생성하지 않습니다.
   - `Repository`, `Work Category`, `Branch Slug`는 비워둡니다.

- `Development Required = Yes`
   - `Repository`를 반드시 선택합니다.
   - `Branch Slug`를 반드시 입력합니다.
   - `Task`는 `Work Category`를 반드시 선택합니다.
   - `Bug`는 `Work Category`를 사용하지 않고 `fix` 브랜치로 생성합니다.

#### 브랜치 자동 생성 규칙

Jira 이슈가 `진행 중`으로 이동되면, Jira Automation이 GitHub 브랜치를 자동 생성합니다.

Task:

```
{Work Category}/{Jira이슈번호}-{Branch Slug}
```

### 이슈 상태 흐름

```
백로그 → 할 일 → 진행 중 → 리뷰 중 → 완료
```

| 상태 | 의미 | GitHub 연동 자동 전환           |
|---|---|---------------------------|
| 백로그 | 스프린트 미배정 | —                         |
| 할 일 | 스프린트 배정됨 | —                         |
| 진행 중 | 개발 시작 | 브랜치 자동 생성 (`SEOUL-12` 포함) |
| 리뷰 중 | PR 오픈 | PR 오픈                     |
| 완료 | 머지됨 | PR 머지                     |

### 스프린트

- 주기: **2주**
- 스프린트 시작 전: Story/Task를 `할 일`로 이동 + 담당자 배정
- 스프린트 종료 전: 미완료 이슈는 다음 스프린트로 이동 또는 백로그 복귀

### GitHub 연동 설정 (최초 1회)

1. Jira 프로젝트 설정 → Apps → **GitHub for Jira** 설치
2. GitHub 저장소 연결
3. Jira 자동화 규칙 추가:
   - PR 오픈 → 이슈 상태를 `리뷰 중`으로 전환
   - PR 머지 → 이슈 상태를 `완료`로 전환

연동 후 브랜치명(`feat/SEOUL-12-...`)과 커밋 메시지(`[#SEOUL-12]`)에 이슈 키가 있으면 Jira 이슈에 자동으로 연결됩니다.
