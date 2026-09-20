# Skin service

피부 분석·피부 리포트·설문 문항 및 답변을 소유하는 Spring Boot 서비스.
상품·좋아요·추천 이력 코드와 다른 실행 서비스의 Gradle 의존성은 없다.

- PostgreSQL: skin-db, 이 서비스의 Flyway가 피부·설문 테이블만 관리한다.
- MongoDB: skin-db, 분석 원본을 보관한다.
- 인증: 루트 .env의 JWT_SECRET을 공유한다.
- 동의 확인: Identity 내부 API GET /internal/v1/users/{userId}/consents/skin-analysis를 X-Service-Key(루트 .env의 SERVICE_API_KEY)로 부른다.
  사용자 토큰은 전달하지 않는다. 동의가 없으면 403, 확인할 수 없으면(키 불일치·장애·타임아웃 포함) 503으로 분석을 중단한다.

호스트에서 직접 실행: 저장소 루트에서 `./gradlew :skin-service:bootRun`(환경변수는 셸·IntelliJ 가 준다).
서비스별 설정은 .env.example을 참고해 .env.local에 둔다. 기본 포트는 8086, 관리 포트는 9096이다.
Docker 실행은 docker compose -f docker-compose-local.yml up --build skin-service.

기존 api-server는 비교 및 전환을 위해 유지한다. 기존 데이터 복사, 운영 게이트웨이 경로 전환,
어드민의 설문 DB 연결 변경은 아직 적용하지 않았다. 새 skin-db에는 기존 분석·설문 답변이 자동 이전되지 않는다.
FastAPI 추천 서비스는 소유권 확인을 거친 리포트·설문 입력을 이 서비스 API로 받는다.
비회원 설문 계산용 내부 API는 SERVICE_API_KEY로 인증하고 답변을 저장하지 않는다.
