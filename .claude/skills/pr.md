# skill: pr

PR을 만들 때의 절차.

## 절차
1. 현재 브랜치가 `main`이 아닌지 확인. `main`이면 브랜치 먼저 만든다.
2. `./gradlew test` 통과 확인.
3. `git log main..HEAD`로 커밋 목록 확인.
4. `git diff main...HEAD`로 전체 변경 내용 파악.
5. Jira 이슈 번호를 사용자에게 묻는다 (없으면 생략).
6. 아직 push 안 됐으면 `git push -u origin {브랜치명}`.
7. 아래 템플릿으로 PR 생성.

## PR 제목 형식
```
{타입}: {제목} [#{Jira이슈번호}]
```
커밋 메시지 형식과 동일.

## PR 본문 템플릿
```
## 작업 내용
- 

## 변경 이유

## 테스트 방법

## 관련 이슈
Closes #YTZU-
```

## 예
```bash
gh pr create \
  --title "feat: 로그인 API 구현 [#YTZU-12]" \
  --body "..."
  --base main
```

## 주의
- 베이스 브랜치는 항상 `main`.
- 머지는 사용자가 직접 한다 (Squash and Merge).
