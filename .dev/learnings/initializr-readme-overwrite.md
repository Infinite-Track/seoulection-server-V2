# Spring Initializr zip 압축 해제 시 기존 파일 덮어쓰기 주의

## 증상 (잠재적)
`curl .../starter.zip` 으로 받은 Spring Initializr 결과를 기존 디렉터리에 `unzip -o`로 풀면,
starter에 포함된 `README.md` / `HELP.md` / `.gitignore`가 **기존 파일을 덮어쓸 수 있음.**
이 프로젝트엔 이미 비전이 담긴 `README.md`가 있었음.

## 원인
- starter.zip에는 기본 `README.md`(Help & docs 링크 모음)와 `HELP.md`가 포함됨.
- `unzip -o`는 확인 없이 덮어씀.

## 결과 / 확인
- 이번엔 결과적으로 기존 `README.md` 내용이 보존됨(`git status`에 modified로 안 잡힘).
  하지만 운에 기대선 안 됨.

## 재발 방지 규칙
- 기존 파일이 있는 디렉터리에 starter를 풀 땐:
  1. 압축 해제 직후 **`git status`로 기존 추적 파일(README 등)이 modified로 변했는지 확인.**
  2. 변했으면 `git checkout -- README.md`로 즉시 복구.
  3. starter의 `HELP.md`는 불필요하면 삭제 가능(보존 의무 없음).
- 안전하게 가려면 starter를 임시 폴더에 풀고 필요한 것만 복사하는 방법도 있음.
