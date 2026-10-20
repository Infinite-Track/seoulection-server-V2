# Skin service

피부 분석·피부 리포트·설문 문항 및 답변을 소유하는 Spring Boot 서비스.
상품·좋아요·추천 이력 코드와 다른 실행 서비스의 Gradle 의존성은 없다.

- PostgreSQL: skin-db, 이 서비스의 Flyway가 피부·설문 테이블만 관리한다.
- MongoDB: skin-db, 분석 원본을 보관한다(공급자별 구분은 `provider` 필드).
- 리포트(`skin_report`)는 "사진으로 잰 표준 지표"만 저장한다 — 공급자 꼬리표(`provider`·`model_version`)만 있고 공급자별 컬럼은 없다.
  설문 값·핵심 고민(`topConcerns`)·표기(`label`)는 저장하지 않고 조회 때 합치고 붙인다(V14). 설문이 없으면 수분·유분·거칠기·민감은
  응답에서 빠진다(사진 값으로 대신하지 않는다). 추천 서버는 없는 지표를 건너뛴다.
- 인증: 루트 .env의 JWT_SECRET을 공유한다.
- 동의 확인: Identity 내부 API GET /internal/v1/users/{userId}/consents/skin-analysis를 X-Service-Key(루트 .env의 SERVICE_API_KEY)로 부른다.
  사용자 토큰은 전달하지 않는다. 동의가 없으면 403, 확인할 수 없으면(키 불일치·장애·타임아웃 포함) 503으로 분석을 중단한다.

호스트에서 직접 실행: 저장소 루트에서 `./gradlew :skin-app:bootRun`(환경변수는 셸·IntelliJ 가 준다).
서비스별 설정은 .env.example을 참고해 .env.local에 둔다. 기본 포트는 8086, 관리 포트는 9096이다.
Docker 실행은 docker compose -f docker-compose-local.yml up --build skin-app.

기존 api-server는 비교 및 전환을 위해 유지한다. 기존 데이터 복사, 운영 게이트웨이 경로 전환,
어드민의 설문 DB 연결 변경은 아직 적용하지 않았다. 새 skin-db에는 기존 분석·설문 답변이 자동 이전되지 않는다.
FastAPI 추천 서비스는 소유권 확인을 거친 리포트·설문 입력을 이 서비스 API로 받는다.
비회원 설문 계산용 내부 API는 SERVICE_API_KEY로 인증하고 답변을 저장하지 않는다.

## 이벤트 계약과 Kafka

빌드할 때 private CodeArtifact의 `com.seoulection:event-contracts:0.6.0`을 읽는다. 로컬에서는
AWS SSO 로그인 후 다음 세 환경변수를 셸 또는 IntelliJ Gradle 환경에 넣는다.

```sh
export CODEARTIFACT_USERNAME=aws
export CODEARTIFACT_AUTH_TOKEN="$(aws codeartifact get-authorization-token --domain seoulection --domain-owner 091974775936 --region us-east-1 --profile seoulection --query authorizationToken --output text)"
export CODEARTIFACT_MAVEN_URL="$(aws codeartifact get-repository-endpoint --domain seoulection --domain-owner 091974775936 --repository packages --format maven --region us-east-1 --profile seoulection --query repositoryEndpoint --output text)"
```

실행 시에는 `KAFKA_BOOTSTRAP_SERVERS`가 필수다. `KAFKA_CONSUMER_GROUP_ID`는 생략하면
`skin-app`을 사용한다. CodeArtifact 값은 빌드 시에만 필요하며 실행 이미지에는 넣지 않는다.

비동기 사진 분석에는 다음 실행 환경도 필요하다.

```dotenv
SKIN_IMAGES_BUCKET=private-skin-image-bucket
AWS_REGION=us-east-1
# AWS 밖의 로컬 S3 호환 저장소에서만 지정
S3_ENDPOINT=http://localhost:9000
```

AWS에서는 access key를 컨테이너 환경변수로 저장하지 않고 Pod Identity/IRSA로 해당 bucket의
`s3:PutObject`, `s3:GetObject`, `s3:DeleteObject` 최소 권한을 준다. 객체 key는
`analysis/{requestId}/{front|left|right}`이고 public ACL이나 presigned URL은 이벤트에 넣지 않는다.

`POST /api/v1/skin/analysis-requests`는 자체 모델(Kafka 워커)에 분석을 맡긴다(사진 정면·왼쪽·오른쪽 **3장 필수** — 워커가 세 방향을 모두 요구한다) — 사진을 S3에 저장 → 요청 행(`skin_analysis_request`, PENDING, 선명도 보관)을 커밋 → 요청 이벤트 발행.
응답은 `202 Accepted`와 `{ "requestId": "...", "status": "PENDING" }`이고 결과는 상태 조회를 폴링해 받는다. 리포트는 여기서 만들지 않는다.
S3·Kafka 단계가 실패하면 요청 행·S3 객체를 되돌린다.
`SKIN_SHADOW_ANALYZER=ailabtools`면 같은 사진을 AILabTools로 백그라운드에서 한 번 더 분석해 **원문만** Mongo에 남긴다
(`skin_analysis_raw.requestId`로 묶인다) — 모델 전환기 비교용이며 응답·리포트에는 영향이 없고, 실패해도 로그만 남는다.

`skin.analysis.completed.v1`(계약 0.6.0)을 소비하면 **모델이 리포트를 만든다** — 이벤트 본문을 모델 원문으로 Mongo에(provider=model,
요청 id·모델 버전·실제 쓴 사진 방향 `usedViews`) → 얼굴 전체 등급 `totalScore`의 모공·주름·색소 기대값(`expected`)을 점수로 바꿔
(`ModelGrade`: `1 - expected/(클래스 수-1)`, 모공 4단계·주름 7단계·색소 5단계) `skin_report`(provider=model, `model_version`)에 →
피부 타입은 설문 `SKIN_TYPE_CHECK`에서(모름·무응답이면 null) → 요청 행에 `report_id`와 결과 본문(설문과 합친 최종 리포트, `/analyze`
응답과 같은 형태). 부위별 결과 `regionScores`·모공 개수·주름 Ra·피부 나이는 표준 지표가 아니라 원문에만 남는다.
실패(`FAILED`)는 실패 코드를 남긴다.
같은 이벤트가 두 번 오면 두 번째는 건너뛴다.
프론트는 `GET /api/v1/skin/analysis-requests/{requestId}`를 몇 초 간격으로 불러(폴링) `{ requestId, status, failureReason, report }`를
받는다 — 대기 중이면 `status: PENDING`, 끝나면 완료 때 저장한 본문 그대로다. 본인 요청이 아니면 404.
어느 포드든 DB만 읽으므로 포드 수와 상관없다(2026-10-21 SSE 에서 바꿨다 — 컨트롤러 주석 참조).

### 비회원(광고 유입) 사진 분석

`POST /api/v1/skin/guest-analyze`(공개, multipart `image`·`left_image`·`right_image`·`consentAccepted`·`consentVersion`)는
로그인 없이 한 번 분석한다. 사진은 정면·왼쪽·오른쪽 **3장 필수**다(자체 모델이 세 방향을 모두 요구한다 — 회원 경로는 1장도 받는다). `consentVersion` 이 `GUEST_SKIN_CONSENT_VERSION`(기본 1.2)과 다르면 분석하지 않는다.
분석기는 `SKIN_GUEST_ANALYZER`(mock / ailabtools / model)이고, 운영은 자체 모델의 **동기 HTTP**(`SKIN_MODEL_URL` 의 `POST /analyze`)다.
모델 서버 응답은 완료 이벤트(계약 0.7.0)와 같은 모양이라 회원과 같은 변환(부위별 `metrics` 등급 평균)으로 리포트를 만든다.
사진·결과를 S3·Mongo·Postgres·Kafka 어디에도 남기지 않는다. 응답은 회원 리포트와 같은 모양에 `trustedCategoryKeys`(사진으로 잰 지표),
`claimToken`(2시간·1회용 서명 토큰), `analysisId` 를 더한다.
로그인 뒤 `POST /api/v1/skin/guest-analyze/claim` `{claimToken}` 이 회원 동의를 확인하고 리포트로 저장한다(provider·model_version 꼬리표,
`raw_id` null, 피부 타입은 분석기 값 → 없으면 설문). 같은 티켓을 다시 보내면 409 `GUEST_ANALYSIS_ALREADY_CLAIMED`(Redis `guest-claim:used:{analysisId}`).

비회원 추천은 recommendation-app 의 `POST /api/v1/products/guest-photo-recommend` 가 skin 내부 API
`POST /internal/v1/guest/photo-recommendation-input` 으로 사진 지표(비회원 분석기의 신뢰 지표만)와 설문 답을 합쳐 계산한다.
어느 지표가 사진에서 오는지는 `PhotoAnalysisProvider` 한곳에서 정한다(자체 모델: 모공·주름·색소).

### 추천 피드백

`POST /api/v1/feedback`(공개) `{source, message(≤1000), skinReportId?, guestAnalysisId?}` → 201 `{id}`.
`source` 는 `PHOTO_RECOMMENDATION`(비회원 사진만)·`REFINED_RECOMMENDATION`(비회원 설문 정교화)·`MEMBER_RECOMMENDATION`.
회원이면 자기 리포트일 때만 `skinReportId` 를 남기고, 비회원이면 `guestAnalysisId`(guest-analyze 의 `analysisId`)만 남긴다.
비회원 분석을 claim 하면 같은 분석 id 의 피드백이 그 회원·리포트로 이어진다.
`GET /api/v1/feedback/status?skinReportId=`(로그인)는 그 리포트에 정교화·회원 추천 피드백을 보냈는지 답한다(남의 리포트는 항상 false).
회원 탈퇴 이벤트를 받으면 피드백도 함께 지운다.
회원 탈퇴 시 `skin_analysis_request`도 함께 지운다.

마지막 피부 리포트가 기본 14일을 넘으면 매일 03:00 UTC 스캔에서
`skin.analysis.expired.v1`을 발행한다. 같은 리포트의 재알림은 기본 7일 간격이며 DB의
`expired_reminder_sequence`/`expired_last_sent_at`으로 중복과 순서를 관리한다. 새 분석 리포트가
생기면 새 행의 sequence가 0에서 다시 시작한다. 환경별로 `SKIN_EXPIRATION_THRESHOLD`,
`SKIN_EXPIRATION_REMINDER_INTERVAL`, `SKIN_EXPIRATION_BATCH_SIZE`, `SKIN_EXPIRATION_CRON`을 덮어쓸 수 있다.
