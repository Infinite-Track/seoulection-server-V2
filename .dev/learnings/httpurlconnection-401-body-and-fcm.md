# HttpURLConnection 은 401 응답 본문을 버린다 — FCM 오류 분류가 조용히 틀어진다 (2026-09-15)

## 증상

FCM 계약 테스트에서 `THIRD_PARTY_AUTH_ERROR`(401, APNs 설정 오류)를 받았는데 결과가 `TEMPORARY_FAILURE` 가 아니라
**`DELIVERED`** 였다. 같은 모양의 404(`UNREGISTERED`)는 정상 분류됐다.

## 원인 (실측)

`RestClient` 의 요청 팩토리별로 "본문 있는 POST → 401/404 + JSON 본문"을 받아 `RestClientResponseException.getResponseBodyAsString()` 를 찍었다.

| 팩토리 | 401 | 404 |
|---|---|---|
| `SimpleClientHttpRequestFactory` (`HttpURLConnection`) | **빈 문자열** | 본문 그대로 |
| `JdkClientHttpRequestFactory` (`java.net.http.HttpClient`) | 본문 그대로 | 본문 그대로 |

`HttpURLConnection` 은 스트리밍 모드(본문을 실은 요청)에서 401 을 인증 재시도 대상으로 취급하고, 재시도할 수 없으니 응답 본문을 넘겨주지 않는다.
→ errorCode 가 null → "우리 액세스 토큰이 거절됐다"로 오판 → 토큰 재발급 후 재시도 → 스텁의 두 번째 응답(200)으로 **성공 처리**.
운영이었다면 APNs 키 오류를 영영 모르고 매 발송마다 토큰 서버를 두 번 부른다.

## 처방

- 오류 **본문**으로 분류하는 외부 API 어댑터는 `JdkClientHttpRequestFactory` 를 쓴다(`FcmConfig.assemble`).
- 계약 테스트는 운영과 **같은 조립 메서드**로 어댑터를 만든다. 테스트가 HTTP 클라이언트를 따로 고르면 이 버그를 못 잡는다.
- 기존 어댑터 점검: `AiLabToolsSkinAnalyzer` 는 `SimpleClientHttpRequestFactory` 지만 본문으로 가르는 것은 400·422 뿐이라 영향 없음.
  `RestNewProductFeed`·`RestNotificationAudience` 는 오류 본문을 읽지 않는다. **401 본문에 의미가 있는 API 를 붙일 때만** 문제가 된다.

## 곁가지: `ApplicationContextRunner` 에는 `ApplicationConversionService` 가 없다

`@Value("${x:3s}") Duration` 이 맨 러너에서는 "String → Duration 변환 불가"로 죽는다(`SpringApplication` 은 등록해 준다).
🔴 **"기동 실패해야 한다" 단언이 엉뚱한 이유로 공짜 통과한다.** 실패 메시지까지 단언해서 드러났다.
✅ `.withInitializer(ctx -> ctx.getBeanFactory().setConversionService(ApplicationConversionService.getSharedInstance()))`.

## 곁가지: 루트 빌드 컨텍스트에 `.env` 가 실려 가고 있었다

Dockerfile 1단계가 `COPY . .` 라 `.dockerignore` 에 없는 것은 전부 빌드로 간다. `.env`(JWT_SECRET·SERVICE_API_KEY)가 빠져 있었다.
`secrets/`·`*firebase-adminsdk*.json`·`.env*` 를 추가하고, 더미 파일을 두고 `COPY . /ctx` 빌드로 제외를 확인했다.
