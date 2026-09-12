# Product trending

사용자 홈의 `Trending in Korea` 계산을 소유할 V2 모듈 골격이다.

- MongoDB의 영상·리뷰 언급 원천을 읽는다.
- product-service PostgreSQL의 정책·외부 지표·계산 결과를 소유한다.
- 계산 완료 후 활성 스냅샷을 교체한다.
- 기본 상태에서는 스케줄러가 비활성화되어 실행되지 않는다.

실제 계산 구현과 마이그레이션이 추가된 뒤 `TRENDING_SCHEDULER_ENABLED=true`로 활성화한다.
