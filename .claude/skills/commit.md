# skill: commit

커밋을 만들 때의 절차.

## 절차
1. `./gradlew test` 통과 확인 (실패 시 커밋하지 않는다).
2. `git status` / `git diff`로 의도한 변경만 들어갔는지 확인.
3. 관련 변경만 스테이징 (무관한 파일 섞지 않기).
4. Jira 이슈 번호를 사용자에게 묻는다 (모르면 생략 가능).
5. 커밋 메시지 작성 (아래 형식).
6. push는 사용자가 요청할 때만.

## 메시지 형식
```
{타입}: {제목} [#{Jira이슈번호}]
```
- 제목은 **한글**, 명사형으로 마무리 (`구현`, `수정`, `추가`, `제거`)
- 제목 50자 이내
- Jira 이슈 번호가 없으면 `[#YTZU-?]` 부분 생략
- 타입: `feat` / `fix` / `refactor` / `test` / `docs` / `chore`
- 본문(선택): **왜** 바꿨는지. 무엇을 바꿨는지는 diff가 말해준다.
- 마지막 줄에 공동 작성자 표기:
  ```
  Co-Authored-By: Claude Sonnet 4.6 <noreply@anthropic.com>
  ```

## 예
```
feat: 로그인 API 구현 [#YTZU-12]

세션 기반 인증. Spring Security 없이 HttpSession 직접 사용.

Co-Authored-By: Claude Sonnet 4.6 <noreply@anthropic.com>
```

## 주의
- 기본 브랜치에 직접 커밋해야 하면 먼저 브랜치를 판다.
- 큰 작업은 커밋 전 `.dev/task-logs/`에 기록.
