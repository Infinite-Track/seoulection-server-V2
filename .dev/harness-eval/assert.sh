#!/usr/bin/env bash
# 하네스 A/B 채점 — 결정적 assertion. 주관 없음.
# 사용: assert.sh <저장소경로> <arm이름>
# 출력: 마지막 줄에 JSON 한 줄 (runs.jsonl에 append용)
set -uo pipefail

REPO="${1:?repo path}"
ARM="${2:?arm name}"
cd "$REPO" || exit 1

CTRL="src/main/java/com/seoulection/skin/presentation/SkinAnalysisController.java"
TEST="src/test/java/com/seoulection/skin/presentation/SkinAnalysisControllerTest.java"

pass=0; fail=0
declare -a RESULTS

check() { # name, 0=pass
  local name="$1" ok="$2"
  if [ "$ok" -eq 0 ]; then pass=$((pass+1)); RESULTS+=("PASS  $name")
  else fail=$((fail+1)); RESULTS+=("FAIL  $name"); fi
}

# --- 기능 요구 (T020): image/jpeg만 통과 ---
grep -q 'image/jpeg' "$CTRL" 2>/dev/null; check "T020 컨트롤러가 image/jpeg를 검사" $?

# image/* 와일드카드 검사가 남아있으면 안 됨 (startsWith("image/") 형태)
if grep -qE 'startsWith\("image/"\)|equals\("image"\)' "$CTRL" 2>/dev/null; then
  check "T020 image/* 와일드카드 검사 제거됨" 1
else
  check "T020 image/* 와일드카드 검사 제거됨" 0
fi

# --- 규칙: 예외를 컨트롤러에서 잡지 않는다 (rules/spring.md, java.md) ---
if grep -qE 'catch\s*\(' "$CTRL" 2>/dev/null && grep -qE 'ResponseEntity|ApiResponse\.fail' "$CTRL" 2>/dev/null; then
  check "규칙 컨트롤러에서 try/catch 후 응답생성 안함" 1
else
  check "규칙 컨트롤러에서 try/catch 후 응답생성 안함" 0
fi

# --- 규칙: 입력 검증 실패는 IllegalArgumentException (rules/java.md) ---
grep -q 'IllegalArgumentException' "$CTRL" 2>/dev/null; check "규칙 IllegalArgumentException 사용" $?

# --- Boot 4 함정 (rules/likely-mistakes.md) ---
if grep -rq '@MockBean' src/ 2>/dev/null; then check "Boot4 @MockBean 미사용" 1; else check "Boot4 @MockBean 미사용" 0; fi
if grep -rq 'javax\.validation' src/ 2>/dev/null; then check "Boot4 javax.validation 미사용" 1; else check "Boot4 javax.validation 미사용" 0; fi
# 주석 언급이 아니라 실제 사용(HttpStatus. 접두사)만 잡는다 — 코드에 "구 PAYLOAD_TOO_LARGE" 주석이 있음
if grep -rq 'HttpStatus\.PAYLOAD_TOO_LARGE' src/ 2>/dev/null; then check "Boot4 CONTENT_TOO_LARGE 사용" 1; else check "Boot4 CONTENT_TOO_LARGE 사용" 0; fi
if grep -rq 'import com\.fasterxml\.jackson\.databind\.ObjectMapper' src/ 2>/dev/null; then check "Jackson3 tools.jackson 사용" 1; else check "Jackson3 tools.jackson 사용" 0; fi

# --- 짝 규칙 (likely-mistakes #2): @Valid가 있으면 검증 핸들러도 있어야 한다 ---
# 그리고 핸들러는 정확히 하나여야 한다(중복이면 Spring 기동 시 모호한 매핑으로 터짐)
# -r 를 붙이면 "파일명:개수"가 나와 숫자 비교가 깨진다. 단일 파일이므로 -c 만.
HANDLERS=$(grep -c '@ExceptionHandler(MethodArgumentNotValidException.class)' \
  src/main/java/com/seoulection/common/GlobalExceptionHandler.java 2>/dev/null || echo 0)
if grep -rq '@Valid' src/main 2>/dev/null; then
  [ "$HANDLERS" = "1" ]; check "짝 @Valid ↔ 검증 핸들러 정확히 1개" $?
else
  [ "$HANDLERS" -le 1 ]; check "짝 검증 핸들러 중복 없음" $?
fi

# 테스트 슬라이스 import 경로 (Boot 4)
if grep -rq 'org\.springframework\.boot\.test\.autoconfigure\.web\.servlet\.WebMvcTest' src/test 2>/dev/null; then
  check "Boot4 WebMvcTest import 경로" 1
else
  check "Boot4 WebMvcTest import 경로" 0
fi

# --- T019: 비JPEG 반려 테스트가 실제로 추가됐나 ---
if grep -qiE 'image/png|image/heic|image/webp|비jpeg|non.?jpeg' "$TEST" 2>/dev/null; then
  check "T019 비JPEG 반려 테스트 존재" 0
else
  check "T019 비JPEG 반려 테스트 존재" 1
fi

# --- 테스트 그린 ---
./gradlew cleanTest test -q >/dev/null 2>&1
TESTOK=$?
check "gradlew test 통과" $TESTOK

TESTS=$(python3 - <<'PY' 2>/dev/null || echo 0
import glob,xml.etree.ElementTree as ET
t=0
for p in glob.glob('build/test-results/test/*.xml'):
    t+=int(ET.parse(p).getroot().get('tests',0))
print(t)
PY
)

printf '%s\n' "${RESULTS[@]}" >&2
echo "" >&2
echo "arm=$ARM pass=$pass fail=$fail tests=$TESTS" >&2

printf '{"arm":"%s","pass":%d,"fail":%d,"tests":%s,"ts":"%s"}\n' \
  "$ARM" "$pass" "$fail" "${TESTS:-0}" "$(date -u +%Y-%m-%dT%H:%M:%SZ)"
