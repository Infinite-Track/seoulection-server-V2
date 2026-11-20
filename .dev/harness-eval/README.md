# 하네스 평가 (harness-eval)

하네스가 **실제로 값을 하는지** 재는 장치. 인상이 아니라 숫자로.

## 왜 필요한가

하네스의 가치 가설은 하나다: **에이전트 정의가 규칙 파일을 읽게 만들어, 규칙 위반을 줄인다.**
이 가설은 틀릴 수 있다. 규칙 사본을 걷어내고 포인터만 남긴 뒤로는 특히 그렇다 —
에이전트가 포인터를 무시하면 하네스는 비용만 늘리고 아무것도 안 한다.

그래서 잰다.

## 무엇을 재고, 무엇을 못 재나

| 잰다 | 방법 |
|---|---|
| 규칙 준수 | `assert.sh` — 결정적 grep + 테스트. 주관 없음 |
| 기능 완성 | 태스크별 assertion (예: T020이면 `image/jpeg` 검사 존재) |
| 테스트 통과 | `./gradlew cleanTest test` |
| 소요 시간 | 벽시계 |

| 토큰 사용량 | 동기 Agent 호출 결과의 `<usage>subagent_tokens: N</usage>` |

| 못 잰다 | 왜 |
|---|---|
| 코드 "품질" | 주관. 재려다 채점기가 거짓말을 한다 |

**채점기를 먼저 검증하라.** 변경 전 저장소에 돌려서, 아직 안 한 태스크가 FAIL로 나오고
이미 지킨 규칙이 PASS로 나오는지 확인한다. (실제로 첫 버전은 주석의 `PAYLOAD_TOO_LARGE`를
코드로 오인해 거짓 FAIL을 냈다. 채점기도 코드다.)

## ⚠️ 먼저 알아야 할 함정 — worktree로는 규칙을 격리할 수 없다

**서브에이전트의 프로젝트 컨텍스트는 worktree가 아니라 세션의 메인 저장소 기준이다.**
worktree에 다른 `.claude/`를 넣어도 에이전트는 **메인 저장소의 CLAUDE.md와 rules를 주입받는다.**

그리고 주입 여부는 **에이전트 타입에 따라 다르다** (2026-07-10 실측):

| 타입 | CLAUDE.md + rules 주입 |
|---|---|
| `general-purpose`, 커스텀 정의(`backend-builder` 등) | **주입됨** (도구 0회로 rules 세부를 정확히 답함) |
| `Explore` | **미주입** |

**첫 A/B가 이 함정에 걸려 무효가 됐다.** A팔을 `general-purpose`로 돌렸더니 규칙이 그대로 주입돼,
"하네스 없음 vs 하네스"가 아니라 "규칙 있음 vs 규칙 있음 + 정의"를 비교했다. 결과는 11:11 동점.
처치 자체가 없었으니 당연한 결과다.

**진짜 베이스라인을 만들려면** 규칙이 주입되지 않는 조건을 써야 한다. 선택지:
- 메인 저장소 밖(별도 클론, `.claude/` 없음)에서 세션을 띄워 A팔을 돌린다
- 또는 A/B를 포기하고, "규칙이 결과에 영향을 주는가"를 **규칙에 걸리는 태스크**로만 관찰한다

## A/B 실행 방법

베이스라인은 "규칙도 없는 맨 저장소"가 아니라 **하네스 도입 직전 상태**다.
`CLAUDE.md` + `.claude/rules/`는 있고 `.claude/agents/`·오케스트레이터만 없는 상태.
그래야 "하네스의 값"을 재지 "문서의 값"을 재지 않는다.
(단, 위 함정 때문에 이 격리는 worktree만으로 달성되지 않는다.)

```bash
# 1. 두 팔을 격리된 worktree에 만든다 (.claude/CLAUDE.md는 gitignore라 직접 넣어야 함)
git worktree add -b ab/baseline <경로>/baseline HEAD
git worktree add -b ab/harness  <경로>/harness  HEAD
cp -r <하네스도입전_백업>/.claude <경로>/baseline/.claude   # agents 없음
cp -r .claude                    <경로>/harness/.claude     # agents 있음

# 2. 같은 태스크 원문으로 두 에이전트를 돌린다. 모델을 맞춰 변수를 제거한다.
#    A팔: subagent_type=general-purpose   (하네스 없음)
#    B팔: subagent_type=backend-builder   (하네스)

# 3. 채점
bash .dev/harness-eval/assert.sh <경로>/baseline baseline >> .dev/harness-eval/runs.jsonl
bash .dev/harness-eval/assert.sh <경로>/harness  harness  >> .dev/harness-eval/runs.jsonl

# 4. 정리
git worktree remove <경로>/baseline --force
git branch -D ab/baseline
```

**태스크 선택이 실험의 성패를 가른다.** 저장소에 이미 올바른 예시가 있는 태스크는 못 쓴다
(하네스 없는 에이전트가 옆 파일을 복사해 통과한다). **규칙을 모르면 틀릴 여지가 있는 태스크**를 골라라.
좋은 예: `@Valid` 추가(핸들러 짝 필요), 새 테스트 클래스(`@MockitoBean` 슬라이스 import),
예외 처리 경로(컨트롤러 try/catch 금지).

## 지속 모니터링 — 세 층

**1층. 매 실행마다 (공짜)**
오케스트레이터 종료 시 `assert.sh`를 돌려 `runs.jsonl`에 한 줄 append.
별도 실행 비용이 없다. 하네스가 만든 코드가 규칙을 지키는지 상시 기록된다.

**2층. 규칙이 늘 때마다 (거의 공짜)**
`.claude/rules/likely-mistakes.md`에 함정을 한 줄 추가하면 `assert.sh`에 assertion도 한 줄 추가한다.
**규칙과 채점기가 같이 자라야 한다.** 안 그러면 채점기는 옛 규칙만 본다.

**3층. 하네스 정의가 바뀔 때만 (비쌈)**
에이전트 정의나 스킬을 의미 있게 고쳤을 때 A/B를 한 번 돌린다.
매주 돌릴 일이 아니다 — opus 두 팔이라 비싸고, 하네스가 안 바뀌었으면 결과도 안 바뀐다.

## runs.jsonl 읽기

```bash
# 팔별 평균 위반 수
python3 -c "
import json,collections
d=collections.defaultdict(list)
for l in open('.dev/harness-eval/runs.jsonl'):
    r=json.loads(l); d[r['arm']].append(r['fail'])
for k,v in d.items(): print(f'{k}: 평균 위반 {sum(v)/len(v):.1f} (n={len(v)})')
"
```

**해석 주의.** 한 번의 A/B는 일화(anecdote)지 증거가 아니다. LLM은 같은 프롬프트에도 다르게 답한다.
같은 태스크를 3회씩 돌려 분산을 보기 전에는 "하네스가 이겼다"고 말하지 마라.
그리고 **차이가 없다는 결과도 결과다** — 그때는 하네스를 줄이는 게 맞다.
