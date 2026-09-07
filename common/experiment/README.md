# 공통 실험 연동

`FeatureFlagEvaluator`는 식별자와 flag key를 받아 원시 값과 평가 상태를 반환한다.
`PostHogFeatureFlagEvaluator`가 SDK 호출과 종료를 담당하며 SDK 타입은 공개 계약에 노출하지 않는다.

- `SUCCESS`: Boolean/String 등 실제 값. `false`도 성공한 평가다.
- `MISSING`: 값이 없음.
- `DISABLED`: 앱에서 비활성화했거나 토큰이 없음.
- `INVALID_INPUT`: 식별자 또는 flag key가 없음.
- `FAILED`: SDK 호출/평가 실패.

공통은 실패를 control/test로 변환하지 않는다. 실험 키, variant 해석, 접근 허용과
실패 시 대체 동작은 소비 서비스가 결정한다. 클라이언트 생성 팩토리는 공통이 제공하고,
실행 앱의 Configuration이 환경설정과 빈 등록·종료를 담당한다.
사용자 행동 이벤트 capture 기능은 이 모듈의 현재 범위에 포함되지 않는다.
