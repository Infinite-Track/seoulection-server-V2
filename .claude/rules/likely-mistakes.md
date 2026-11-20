# 내가 자주 틀리는 것 (DO / DON'T)

> 이 파일은 **검증된 함정**만 모은다. 당위적 원칙이 아니라 "실제로 깨졌거나 깨질 게 확실한 것".
> 새 함정을 겪으면 여기에 한 줄 추가하고, 가능하면 근거(jar 확인 등)를 남긴다.
>
> ⚠️ **처방만 적고, "지금 코드가 이렇다"는 상태 서술은 적지 말 것.** 코드는 변하고 문서는 안 변한다.
> 실제로 #2가 "핸들러가 없다"고 적힌 채 낡아, 있는 핸들러를 또 추가하게 만들 뻔했다(2026-07-10 발견).
> 상태가 궁금하면 코드를 열게 하라: "…를 확인한다. 없으면 추가한다."

## 1. 테스트 모킹 — `@MockBean` 쓰지 말 것 (Boot 4에서 제거됨)
- ❌ `@MockBean` → Boot 4 test jar에 **클래스 자체가 없음**. 컴파일 실패.
- ✅ `@MockitoBean` (`org.springframework.test.context.bean.override.mockito.MockitoBean`).
- ✅ 더 나은 선택: 의존성 없는 실제 구현은 모킹 말고 `@Import`로 주입 (예: `MockSkinAnalyzer`).
- 근거: `spring-boot-test-4.1.0.jar`에 `MockBean.class` 부재 / `spring-test`에 `MockitoBean.class` 존재 확인(2026-06-22).

## 2. `@Valid` 붙이면 검증 핸들러도 같이 추가할 것
- `@Valid`를 붙였는데 `GlobalExceptionHandler`에 `MethodArgumentNotValidException` 핸들러가 없으면
  검증 실패가 400이 아니라 **500으로 샌다.** catch-all `@ExceptionHandler(Exception.class)`가 삼키기 때문.
- ✅ **먼저 `GlobalExceptionHandler`를 열어 핸들러가 있는지 확인한다.**
  - 있으면 그대로 둔다. **같은 예외 핸들러를 하나 더 추가하지 말 것** — 같은 `@RestControllerAdvice` 안에
    동일 예외 핸들러가 둘이면 Spring이 기동 시 모호한 매핑으로 터진다.
  - 없으면 아래를 추가한다:
  ```java
  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException e) {
      String msg = e.getBindingResult().getFieldErrors().stream()
              .findFirst().map(fe -> fe.getDefaultMessage()).orElse("잘못된 입력입니다.");
      return ResponseEntity.badRequest().body(ApiResponse.fail("INVALID_INPUT", msg));
  }
  ```

## 3. 검증 애너테이션은 `jakarta.*` (javax 아님)
- ❌ `javax.validation.constraints.NotNull`
- ✅ `jakarta.validation.constraints.NotNull` (이 프로젝트: jakarta.validation-api 3.1.x).
- Boot 3+는 전부 jakarta. javax import는 컴파일 실패.

## 4. 의존성은 `spring-boot-starter-webmvc` (구 `-web` 아님)
- Boot 4에서 `-web` → `-webmvc`로 개명. `build.gradle.kts`에 web 기능 추가 시 주의.
- 관련: `.dev/learnings/springboot4-package-relocation.md` (테스트 슬라이스 import도 이동함).

## 4b. Jackson 3 — `ObjectMapper`는 `tools.jackson.*` (annotation만 `com.fasterxml`)
- Boot 4는 **Jackson 3**. 헷갈리는 점: 패키지가 둘로 쪼개짐.
  - ✅ 애너테이션: `com.fasterxml.jackson.annotation.*` (`@JsonProperty`, `@JsonIgnoreProperties`) — 그대로.
  - ✅ databind: `tools.jackson.databind.ObjectMapper` (구 `com.fasterxml.jackson.databind.ObjectMapper`).
- 증상: main(애너테이션)은 컴파일되는데 test의 `com.fasterxml.jackson.databind.ObjectMapper`만 "does not exist".
- 근거: 클래스패스에 `jackson-databind-3.1.x.jar` → `tools/jackson/databind/ObjectMapper.class` 확인(2026-06-23).
- 외부 JSON DTO는 `@JsonIgnoreProperties(ignoreUnknown = true)` 필수(plain `new ObjectMapper()`는 unknown에 실패).

## 4c. `HttpStatus.PAYLOAD_TOO_LARGE` deprecated (Boot 4/Spring 7)
- ❌ `HttpStatus.PAYLOAD_TOO_LARGE` → deprecated. HTTP 스펙이 413을 "Content Too Large"로 개명.
- ✅ `HttpStatus.CONTENT_TOO_LARGE` (값 413 동일, 동작 동일).
- 증상: 컴파일은 되지만 javac `Note: ... uses a deprecated API` (org.gradle 빌드에 경고로 묻힘 → `-Xlint:deprecation`으로만 보임).
- 근거: `./gradlew compileJava --init-script(…-Xlint:deprecation)` → `PAYLOAD_TOO_LARGE in HttpStatus has been deprecated` 확인(2026-06-23).

## 5. 시크릿(API 키)을 코드/`application.properties`에 박지 말 것
- 실제 비전 API 연동 시: 키는 **환경변수**로 주입 (`${VISION_API_KEY}`),
  `application.properties`엔 placeholder만. 실제 키 파일은 `.gitignore`.
- 커밋 전 `git diff`에 키 문자열이 없는지 확인.

## 6. 도메인 로직을 컨트롤러에 쓰지 말 것
- 컨트롤러는 검증 + 입력 변환만. 분기/계산/외부호출은 service로.
- (자세한 아키텍처 규칙은 `spring.md`)

## 7. 작업/디버깅 후 기록 남기기
- 의미 있는 작업 → `.dev/task-logs/YYYY-MM-DD.md`.
- 새로 겪은 함정 → `.dev/learnings/` + 이 파일에 한 줄.

## 8. Testcontainers는 2.0 (Boot 4.1 BOM) — 1.x 기억 쓰지 말 것
- ❌ `org.testcontainers:junit-jupiter`/`mongodb`/`postgresql` → 버전 해석 실패.
  ✅ `testcontainers-junit-jupiter`/`testcontainers-mongodb`/`testcontainers-postgresql` (접두사 `testcontainers-`).
- ❌ `org.testcontainers.containers.PostgreSQLContainer`/`MongoDBContainer` → deprecated.
  ✅ `org.testcontainers.postgresql.PostgreSQLContainer`/`org.testcontainers.mongodb.MongoDBContainer`.
- ✅ 새 `PostgreSQLContainer`는 제네릭 아님: `PostgreSQLContainer<?>` → `PostgreSQLContainer`.
- 근거/상세: `.dev/learnings/testcontainers2-boot4.md` (2026-06-28).

## 9. `@DataMongoTest`는 기본 클래스패스에 없다 (Boot 4 모듈화)
- 슬라이스 쓰려면 `spring-boot-data-mongodb-test-autoconfigure` 별도 추가.
- 회피책: 리포지토리 통합 테스트를 `@SpringBootTest + @Import(TestcontainersConfiguration)`로.
  `SeoulectionApplicationTests`와 설정 동일하면 컨텍스트 캐시 공유 → 컨테이너 추가 기동 없음.

## 10. 원본 외부응답은 DTO 말고 `org.bson.Document`로 저장 (무손실)
- DTO(`AiLabToolsResponse`)는 `@JsonIgnoreProperties(ignoreUnknown=true)`라 모르는 필드를 버린다.
  원본 보존이 목적이면 DTO에 매핑하지 말고 원본 JSON을 통째 `org.bson.Document`로.
- `@Document` 애너테이션(`...mapping.Document`)과 필드 타입 `org.bson.Document`는 이름이 겹침 → 필드 타입만 풀패키지.

## 11. `@WebMvcTest`에 Security 자동설정이 없다 — **인증 테스트가 조용히 통과한다**
- Boot 4의 `@WebMvcTest` 슬라이스는 security 자동설정을 **하나도** 안 불러온다(`AutoConfigureWebMvc.imports` 확인).
  `spring-boot-security-test-autoconfigure` 같은 보완 모듈도 **없다**(#9와 달리 "추가하면 되는" 해법이 없음).
- 증상이 고약하다: starter-security를 넣어도 기존 테스트가 **안 깨진다**. Security가 안 걸렸을 뿐인데 초록불이라 넘어간다.
- 슬라이스에서 Security를 태우려면 자동설정을 직접 끌어온다 (**패키지 이동됨** — 구 `boot.autoconfigure.security.*` 아님):
  ```java
  @Import(SecurityConfig.class)
  @ImportAutoConfiguration({
      org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
      org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration.class,
  })
  ```
- ✅ 더 안전한 선택: 인증 경로만큼은 `@SpringBootTest + @AutoConfigureMockMvc`로. 슬라이스 속도보다 "인증이 진짜 걸렸나"가 중요하다.
- ✅ **보안 테스트는 "401이 나오나"만 보지 말고 "200이 나오면 안 되는 요청이 200인가"를 본다.** Security가 아예 없으면 200이 나오지 401이 아니다.
- 근거/상세: `.dev/learnings/boot4-security-slice-silent-pass.md` (2026-07-13).

## 12. Security 필터의 예외는 `GlobalExceptionHandler`가 못 잡는다
- Security 필터체인은 `DispatcherServlet`보다 **앞**이다. 필터가 인증 실패로 요청을 되돌리면 컨트롤러에 도달하지 못하므로
  `@RestControllerAdvice`가 개입할 수 없다 → 401 본문이 `ApiResponse`가 아니라 **Boot 기본 에러 JSON**으로 나간다.
- ✅ `AuthenticationEntryPoint`를 만들어 `ApiResponse.fail(...)`를 직접 써 넣는다. 직렬화는 **Jackson 3**(`tools.jackson.databind.ObjectMapper`, #4b).
- ✅ `WWW-Authenticate` 헤더의 `error_description`(`"Jwt expired at ..."`)을 지운다 — 본문만 통일하면 **실패 사유가 헤더로 샌다.**
- ⚠️ 테스트에서 **상태코드만 단언하면 놓친다.** 401은 어차피 나온다. 본문(`error.code`)과 헤더까지 단언할 것.

## 13. Spring Security 7 — 설정 DSL 체이닝 제거됨
- ❌ `http.csrf().disable().cors().and()...` → Security 7에서 **제거**(Boot 3의 Security 6과 다름).
- ✅ 람다 스타일만: `http.csrf(csrf -> csrf.disable())`.

## 14. JWT에 `jjwt`를 쓰지 말 것 (Jackson 2를 끌고 온다)
- `io.jsonwebtoken:jjwt-jackson`은 **`jackson-databind` 2.x**를 전이 의존으로 끌고 온다 → 이 프로젝트(Jackson 3, #4b)의
  클래스패스에 Jackson 2와 3이 **공존**하게 되어, 없어야 할 `com.fasterxml.jackson.databind.ObjectMapper`가 갑자기 잡힌다(#4b의 함정이 악화).
- ✅ `org.springframework.security:spring-security-oauth2-jose` (Nimbus JOSE+JWT). Jackson 2를 안 붙이고,
  Security 7이 `JwtEncoder`/`JwtDecoder`(`NimbusJwtEncoder`/`NimbusJwtDecoder`)를 이미 제공한다.
- 근거: Boot 4.1 BOM 아래 실제 해석 비교(2026-07-13). 상세: `specs/002-jwt-auth/research.md` R1.

## 14a. springdoc은 Boot 4에서 **동작하지만** Jackson 2를 다시 끌고 온다 (#14의 함정 재발)
- `org.springdoc:springdoc-openapi-starter-webmvc-ui:2.8.6`(3.x는 없음, 2.8.x가 최신)은 Boot 4.1/Spring 7에서
  **실제로 기동·생성된다**(2026-07-22 실측: `/v3/api-docs` 200, 19경로·34스키마, 테스트 160개 전부 통과).
  "2.x는 Boot 3용이니 안 될 것"이라는 추정은 틀렸다 — 다만 공짜는 아니다.
- ⚠️ 전이 의존으로 `swagger-core-jakarta` → **`com.fasterxml.jackson.core:jackson-databind:2.x`**가 따라온다.
  `compileClasspath`·`testCompileClasspath` 양쪽에 올라오므로, **없어야 할
  `com.fasterxml.jackson.databind.ObjectMapper`가 다시 import되고 컴파일까지 된다**(#4b·#14의 그 함정).
  앱의 직렬화는 여전히 Jackson 3(`tools.jackson.databind`)다 — 헷갈려 섞으면 런타임에 엉뚱하게 동작한다.
- ✅ `io.swagger.v3.oas.models.*`(OpenApiConfig)만 Jackson 2 계열이고, 그 밖에서 `com.fasterxml...ObjectMapper`를
  import했다면 그건 실수다.
- ⚠️ 스펙 경로(`/v3/api-docs`·`/swagger-ui/**`)는 `SecurityConfig`에 **명시적으로 permitAll**을 넣어야 한다
  (기본값이 보호라 안 넣으면 Postman/브라우저가 401을 받는다). 운영에서는 `SPRINGDOC_ENABLED=false`로 끈다 —
  끄면 두 경로가 404가 되어 permitAll이 여는 것이 없어진다.

## 14b. Nimbus는 짧은 시크릿을 **거부하지 않는다** — 길이 검증을 직접 해야 한다
- "HS256이면 32바이트 미만일 때 라이브러리가 알아서 막아주겠지"는 **틀렸다.** 짧은 키로도 인코더/디코더가 조용히 만들어진다.
  (2026-07-13 테스트로 확인. 계획 단계의 가정이 실측에서 뒤집힌 사례.)
- ✅ 생성자에서 `secret.getBytes(UTF_8).length < 32`면 예외를 던져 **기동을 실패**시킨다.
- ✅ `NimbusJwtDecoder`는 **기본 60초의 시계 오차를 허용**한다. "만료된 토큰은 거부된다" 테스트를 1분 이내 과거로 만들면
  **통과해 버린다** — 5분쯤 과거로 서명할 것.
- ⚠️ 그 60초는 **블랙리스트 TTL에도 번진다.** 취소 기록을 토큰의 `exp`에 딱 맞춰 끊으면, 만료 직후 60초 동안
  **디코더는 통과시키는데 기록은 이미 사라져** 로그아웃한 토큰이 되살아난다. 반대로 "이미 만료됐으니 기록 안 함"
  가드도 같은 이유로 틀린다(만료 30초 지난 토큰은 아직 통한다).
  ✅ TTL은 `exp - now + 60초`로 잡고, **여유분을 더한 뒤에** 음수를 판정한다. (2026-07-14, 옛 코드에서 실패하는 테스트로 확인.)

## 14d. "이 시각 이전 토큰 전부 무효"를 **시각으로** 구현하지 말 것 — `iat`는 초 단위다
- 전 세션 무효화(비밀번호 변경 등)를 `iat < validAfter` 타임스탬프 비교로 짜면, **같은 초에 발급된 토큰이 살아남는다.**
  JWT `iat`는 초 단위(NumericDate)라 밀리초를 못 담는다. 무효화와 토큰 발급이 1초 안에 벌어지면 그대로 통과한다.
- ⚠️ **눈으로는 안 보이고 테스트로만 잡힌다.** 사람 손으로 재현하면 1초가 늘 지나가서 "잘 되는 것처럼" 보인다.
  통합 테스트는 같은 초 안에서 끝나므로 여기서 실패한다. (2026-07-14, 실제로 이 순서로 뒤집혔다.)
- ✅ **세대(generation) 카운터**로 한다: 사용자별 정수를 Redis `INCR`로 올리고, 토큰에 발급 당시 세대를 클레임(`gen`)으로 박는다.
  검증 시 `토큰의 gen != 현재 gen`이면 거부. 정수 비교라 시간 granularity 창이 아예 없다.
- ✅ 리프레시 토큰은 불투명 문자열이라 클레임이 없다 → **저장소 값에 세대를 같이 적는다**(`refresh:{token}` → `{userId}:{gen}`).
  안 그러면 공격자가 옛 리프레시로 **현재 세대의 새 액세스 토큰을 발급받아 복귀**해서 무효화가 무력화된다.
- ⚠️ 세대 키에는 **TTL을 걸지 말 것**(다른 Redis 키들과 반대다). 사용자당 1개라 안 쌓이고, 기한을 걸면 키가 사라지는 순간
  현재 세대가 0으로 돌아가 **아직 유효한 리프레시(세대 1+)를 든 멀쩡한 사용자가 튕겨나간다.**

## 14c. 토큰 갱신(회전)에서 `GET` 후 `DEL`은 race다 — Redis `GETDEL` 한 방으로
- ❌ `opsForValue().get(key)` → (있으면) `delete(key)` → 두 요청이 조회를 나란히 통과해 **둘 다 성공**한다.
  실측: 같은 리프레시 토큰으로 동시 10건 → **10건 전부 갱신 성공**(승자는 1명이어야 함).
- ✅ `opsForValue().getAndDelete(key)` (Redis `GETDEL` — 조회·삭제가 단일 원자 명령).
- ⚠️ **단일 요청 테스트로는 절대 안 잡힌다.** 회전·잠금 류를 만들면 **동시성 테스트를 반드시** 함께 쓴다.
- ⚠️ 블랙리스트 항목엔 **TTL을 반드시** 건다(= 원 토큰의 잔여 수명). 안 걸면 로그아웃할 때마다 키가 영구히 쌓인다.

## 15. Redis: Testcontainers 모듈이 없다 / 프로퍼티는 `spring.data.redis.*`
- ❌ `org.testcontainers:testcontainers-redis` → **해석 실패**(TC 2.0 BOM에 Redis 모듈 없음). 서드파티(`com.redis:...`)도 쓰지 말 것(Jackson 2를 끌고 옴).
- ✅ `new GenericContainer<>("redis:8")` + `@ServiceConnection(name = "redis")`. Boot의 `RedisContainerConnectionDetailsFactory`가
  `Container<?>`를 받아 **이미지 이름으로 매칭**하므로 이걸로 충분하다. (`GenericContainer`는 `org.testcontainers.containers`에 그대로 있다 — #8과 달리 이동 안 함.)
- ⚠️ 그 팩토리는 `spring-boot-testcontainers` jar가 아니라 **`spring-boot-data-redis`** jar 안에 있다(Boot 4 모듈화).
- ✅ 프로퍼티 접두사는 **`spring.data.redis.*`**. `spring.redis.*`는 3.0부터 deprecated(error 레벨).
  (Mongo만 예외적으로 `spring.mongodb.uri`로 개명된 것 — Redis까지 그럴 거라 추측하지 말 것.)

## 16. AILabTools 응답 해석 — 같은 이름의 필드가 **반대 의미**일 수 있다
- 🔴 **`wrinkle_score`가 두 곳에 있고 방향이 반대다.**
  `score_info.wrinkle_score`는 **건강도(높을수록 좋음)**, `*_wrinkle_info.wrinkle_score`는
  **심각도(높을수록 나쁨)**. 부위별 데이터를 쓸 때 섞으면 정확히 반대로 추천한다.
- `score_info` 11개는 **전부 높을수록 좋다** — **벤더 공식 확인**(2026-07-29 지원팀 회신).
  → `topConcerns`는 **최저** 점수부터 뽑는 게 맞다.
- 등급 컷라인은 **벤더 기준을 쓸 것**(임의로 정하지 말 것): `90~100` None/minimal · `70~89` Mild ·
  `50~69` Moderate · `30~49` Severe. (같은 회신.)
- 🔴 **점수 범위를 `0~100`으로 가정하고 정규화하지 말 것 — 하한은 30이다.** 산식상 30 미만이 나와도 API는 **30을 반환**한다
  (**벤더 확정**, 2026-08-01 회신 + `docs/.../skin-analysis-pro/degree-score`). `/100`으로 통과시키면 0~30 구간이 영구히 비어
  **변별폭의 30%를 버린다.** ✅ `(value - 30) / 70`.
  - ⚠️ 단 벤더 표현은 **"for some metrics"**다. **전 지표에 일괄 적용하지 말 것** — 어느 지표에 걸리는지는 위 degree-score 문서에서 확인한다.
- ⚠️ **`area` 계열의 `0`은 "없음"이 아닐 수 있다.** 소수점 2자리 반올림이라 아주 작은 검출 면적이 `0`으로 표시된다(벤더 확인).
  "미검출"과 "너무 작아서 0"을 구분할 방법이 **없다** — 부위별 신뢰도/유효성 지표를 벤더가 제공하지 않는다.
  → `area == 0`을 "해당 부위 깨끗함"으로 해석하지 말 것. 특히 **부위 비율 계산(T존÷뺨 등)의 분모로 쓰면 터진다.**
- ⚠️ 벤더가 준 **지표별 촬영조건 민감도 표**(blackhead=High, pores·oily·rough=Medium-High, wrinkle=Low-Medium …)는
  **참고용이고 우리 실측과 어긋난다.** 벤더는 주름을 Low-Medium이라 하지만 실측에선 거리에 ρ=-1.00으로 무너졌다(#19).
  → **충돌하면 실측이 이긴다.** 벤더 표를 근거로 폐기 판정을 되돌리지 말 것.
- ✅ 블랙헤드·모공은 벤더 스스로 **"absolute measurements가 아니라 skin condition reference"**라고 답했다(2026-08-01).
  절대 수치로 보여주거나 회차 간 비교에 쓰지 말 것.
- `100 − severity`가 성립하는 건 **4개뿐**이다: `water_score`(`water_severity`), `rough_score`(`rough_severity`),
  `sensitivity_score`(`sensitivity_intensity`), `melanin_score`(`melanin_concentration`).
  나머지(모공·블랙헤드·여드름·다크서클 등)는 **자체 가중 계산**이라 severity로 역산하지 말 것. (같은 회신.)
  → 저 4개는 **단일 검출값의 통과**다. 값이 흔들리면 원인은 점수 계산이 아니라 그 검출값이다.
- ⚠️ `severity` **스케일이 필드마다 다르다.** 주름 계열은 `0~3`(**0=None**), 다크서클·눈밑지방은
  `0~2`(**0=Mild**). 하나를 보고 전체에 적용하지 말 것.
- ⚠️ `.value`(존재)와 `_severity`(정도)가 **서로 모순되는 응답이 실제로 온다.** 둘 중 하나만 믿지 말 것.
  (`.value=0`이면 통합 severity 필드가 응답에서 아예 생략되기도 한다 — 문서에 없는 동작.)
- ⚠️ **지표를 의심하기 전에 입력 사진 품질을 의심할 것.** 어두운 사진 한 장에서 주름·색소가 동시에
  검출 실패한 사례가 있다. `image_quality`(`face_ratio`·`hair_occlusion`·`face_orientation`)로 먼저 거른다.
- ✅ 지표를 로직에 쓰기 전에 **극단 사례 2장(깨끗 vs 심각)으로 대조**한다. Mock으로는 절대 안 드러난다.
- ⚠️ **어떤 지표를 쓸지는 이 파일에서 찾지 말 것** — 판정은 실측으로 계속 뒤집힌다(블랙헤드가 두 번 뒤집혔다).
  검증 보고서 아티팩트(메모리 `ailabtools-metric-validation-report`)의 판정표가 유일한 출처다.
- 근거/상세: `.dev/learnings/ailabtools-real-response-findings.md` (2026-07-19),
  `.dev/learnings/ailabtools-shot-condition-reproducibility.md` (2026-07-28, #19).

## 16b. 저장소마다 Java 버전이 **다르다** — 이 저장소는 25, `seoulection-admin`은 17 (2026-09-07 갱신)
- 이 저장소(`seoulection-server-V2`)는 2026-09-07에 toolchain **17 → 25(LTS)**로 올렸다. 그래서 여기서는
  `List.getFirst()`·`SequencedCollection`(21)·레코드 패턴 같은 21+ API를 **써도 된다.**
- 🔴 **함정은 사라진 게 아니라 방향이 뒤집혔다.** `seoulection-admin`은 여전히 toolchain 17이다(2026-09-07 확인).
  여기서 짠 코드를 그쪽으로 옮기면 `cannot find symbol: method getFirst()`로 깨진다.
  → **저장소를 넘나드는 코드 이동 전에 그쪽 `build.gradle.kts`의 `JavaLanguageVersion`을 먼저 열어볼 것.**
  (2026-07-21에는 반대 방향으로 7군데서 터졌다 — 기억이 아니라 파일을 볼 것.)
- 🔴 **자바 버전을 올릴 때 `build.gradle.kts`만 고치면 절반이다.** 같이 바뀌어야 하는 곳:
  각 서비스 `Dockerfile`의 `eclipse-temurin` 태그(buildfiles·builder·런타임 jre **3줄씩**)와
  `.github/workflows/ci.yml`의 `java-version`. Dockerfile을 빠뜨리면 **CI는 초록불인데 이미지 빌드에서만**
  `Cannot find a Java installation ... matching {languageVersion=NN}`으로 터진다.
- 🔴 **모듈 `build.gradle.kts`에 `java { toolchain { } }`이 남아 있으면 루트 값을 덮어쓴다** — 그 모듈만 옛 버전으로 남는다
  (2026-09-11, 새로 생긴 product·skin이 17로 남아 있었다). 올릴 때 `grep -rn JavaLanguageVersion --include='*.kts'`.
- 🔴 **`eclipse-temurin:25-jre`에는 `curl`·`wget`이 없다**(17-jre에는 있었다, 2026-09-11 실측 — `bash`는 있다).
  healthcheck가 `curl`이면 앱은 멀쩡한데 `executable not found`로 unhealthy → **`deploy.sh`가 정상 배포를 롤백**한다.
  ✅ bash `/dev/tcp`로 요청하고 **상태줄 2xx**를 본다(compose에선 `$`를 `$$`로). 베이스 이미지 태그를 바꿀 땐 healthcheck 명령의 실행 파일부터 확인할 것.
- ⚠️ 이 저장소는 **툴체인 자동 다운로드가 꺼져 있다**(`settings.gradle.kts`에 foojay 리졸버 없음).
  로컬에 해당 JDK가 없으면 컴파일 태스크가 `Toolchain download repositories have not been configured`로
  즉시 실패한다 — `brew install --cask temurin@<버전>`으로 직접 설치해야 한다.
  (`~/.gradle/jdks`에 옛 JDK가 auto-provisioned로 남아 있어 "자동으로 받아지겠지"라고 착각하기 쉽다.)

## 16c. 한 테이블을 두 앱이 공유하면 스키마 주인을 하나로 못박을 것
- ❌ 양쪽 다 `ddl-auto=update` → 같은 테이블 DDL을 서로 밀어낸다.
  ✅ 도메인 소유자만 `update`, 소비자는 **`none`**. (예: 설문 마스터 — 주인은 설문을 가진 서비스, 소비자는 seoulection-admin. 주인이 누구인지는 compose 의 DB 배치를 볼 것 — #39.)
- ⚠️ 소비자 쪽 매핑이 어긋나면 **기동이 아니라 쿼리 시점에** 터진다. 게다가 **이 어긋남을 잡는 테스트는 만들 수 없다**
  (소비자 테스트는 자기 매핑으로 스키마를 만드니 항상 자기 자신과 일치한다). 컬럼 변경 시 반대편을 손으로 같이 고칠 것.
- ⚠️ `@Enumerated(STRING)`은 `ddl-auto=update`에서 **CHECK 제약을 자동 생성**한다
  (`CHECK (question_key = ANY (ARRAY['AVOIDANCE','CONCERN']))`). 소비자 앱에만 enum 상수를 추가하고 insert하면 **DB가 거부**한다.
- ⚠️ 시드를 `postgres-init/`에만 두지 말 것 — **볼륨이 빌 때 한 번만** 돈다(기존 로컬 DB·Testcontainers 둘 다 못 덮음).
  ✅ `ApplicationRunner` + `ON CONFLICT DO NOTHING`. 단 **덮어쓰기(upsert)면 안 된다** — 관리자가 고친 값을 재기동마다 되돌린다.
- 근거/상세: `.dev/learnings/two-apps-one-table-boot4.md` (2026-07-21).

## 16d. Mongo 전용 Boot 앱에 JPA를 추가하면 기존 `@SpringBootTest`가 전부 죽는다
- `starter-data-jpa`를 넣는 순간 컨텍스트가 DataSource를 요구한다 → Mongo 컨테이너만 띄우던 기존 테스트들이
  **손대지도 않았는데** 컨텍스트 로딩 실패로 깨진다(원인을 엉뚱한 데서 찾게 된다).
- ✅ 컨테이너를 클래스마다 `@Container`로 두지 말고 공용 `TestcontainersConfiguration`(`@TestConfiguration`)에 모아
  `@Import`한다. 빠뜨리는 실수가 구조적으로 불가능해지고 컨텍스트 캐시도 공유된다.

## 16e. 권한 등급(role)을 추가하면 **인증 필터·403 핸들러·슬라이스 테스트가 한 묶음**이다
- 🔴 **필터가 authority를 채우지 않으면 두 방향 다 조용히 틀린다.** `authenticated()`만 쓰면 낮은 등급 토큰으로
  **보호 API가 200**이 되고(401도 403도 아니다), `hasRole()`만 켜면 **모든 요청이 403**이 된다.
  → role 클레임 발급과 `SimpleGrantedAuthority` 주입은 **같은 변경에서** 한다.
- ✅ 인가 기본값은 `anyRequest().authenticated()`가 아니라 **`anyRequest().hasRole("<최상위등급>")`**으로 둔다.
  그래야 새 엔드포인트가 아무 조치 없이도 낮은 등급에 닫힌다.
- 🔴 `hasRole()` 도입은 **403 경로를 새로 만든다 → #12가 그대로 재발한다.** `AccessDeniedHandler`를 따로
  만들어 `ApiResponse`로 쓰지 않으면 403 본문만 Boot 기본 JSON으로 샌다. **401 핸들러가 있다고 커버되지 않는다.**
  ⚠️ 이때 401로 내리지 말 것 — 프론트가 "로그인 만료"로 오해해 갱신을 시도하고, 갱신은 성공하는데
  화면은 계속 안 되는 루프에 빠진다.
- ⚠️ `SecurityConfig`에 빈을 하나 추가하면 그걸 `@Import`한 **슬라이스 테스트가 전부 컨텍스트 로딩부터 죽는다**
  (손대지도 않은 컨트롤러 테스트가 동시에 터져 원인을 엉뚱한 데서 찾게 된다).
  ✅ `grep -rl "SecurityConfig.class" src/test/java`로 한 번에 찾아 고친다. 테스트가 만드는 인증 주체의
  authority도 실제 필터와 똑같이 채울 것(`List.of()`면 403).
- ⚠️ **배포 시점에 살아 있는 토큰에는 그 클레임이 없다.** 없으면 최상위 등급으로 보고 통과시킨다(거부하면
  전 사용자가 튕긴다). 단 **있는데 모르는 값이면 거부** — 모르는 값을 관대하게 처리하면 그게 권한 상승 경로다.
- 근거/상세: `.dev/learnings/boot4-role-authority-and-403.md` (2026-08-04, 게스트 인증).

## 16f. 미가입 사용자를 다뤄야 하면 **식별자를 없애지 말고 `users` 행을 주라**
- 설문·피부 리포트의 `userId`는 not null이다. "익명"을 nullable userId로 표현하면 **소유권 검사·저장 경로·
  추천 서버 계약까지 연쇄로 갈린다.** 게스트에게도 진짜 PK를 주면 하류를 **하나도 안 고친다.**
- ✅ 가입은 그 행의 UPDATE(승격)로 끝난다 → **데이터 이관 코드가 아예 없다.**
- ✅ `email`/`password`/`nickname`이 `nullable=false`면 컬럼을 풀지 말고 **placeholder**를 넣는다
  (예약 도메인 이메일 + 아무도 평문을 모르는 해시). "이메일 없는 사용자"를 도메인에 들이면 그 분기가 전체로 번진다.
- ⚠️ 게스트 여부 컬럼은 **nullable**이어야 한다(`ddl-auto=update` — #18과 같은 이유). boolean 대신 **시각**으로 두면
  미승격 행 정리 배치 기준이 공짜로 따라온다.
- 🔴 **승격 후에도 옛 게스트 토큰은 만료 전까지 살아 그 계정을 가리킨다** → 그걸로 가입을 한 번 더 부르면
  방금 만든 계정의 이메일·비밀번호를 덮어쓸 수 있다. 재승격 차단 + 승격 시 세대 무효화를 **둘 다** 건다.
  ⚠️ 실제로 먼저 걸리는 건 세대 무효화라 2차 시도는 409가 아니라 **평범한 신규 가입(200)**이 된다 →
  테스트에서 상태코드를 단언하면 틀린다. **"피해자 계정이 무사한가"**를 단언할 것(2026-08-04 실제로 뒤집혔다).

## 16g. 유료 외부 API 앞에는 **호출 횟수 제한**을 두라 — 그리고 그 구현엔 정해진 함정이 있다
- 🔴 **"인증이 걸려 있으니 안전하다"는 틀렸다.** 로그인 사용자도 무제한으로 부를 수 있으면 그게 곧 과금 구멍이다.
  제한은 **호출 경로 자체**(분석 엔드포인트)에 걸어야지, 신원 발급 경로에만 걸면 토큰 하나로 무제한이 된다.
- ❌ `INCR` 후 별도 `EXPIRE` → 그 사이에 죽으면 **TTL 없는 키가 영구히 남아** 그 사용자가 영영 차단된다(#14c와 동형).
  ✅ **Lua 스크립트**로 증가·만료·잔여 TTL을 한 원자 단위로.
- ❌ 매 호출마다 `EXPIRE` → 두드릴 때마다 창이 연장되어 **차단이 안 풀린다.** ✅ **TTL이 없을 때만**(`TTL < 0`).
  ❌ `count == 1`로 "첫 호출"을 판정하지 말 것 — 횟수를 **되돌리는**(`DECR`) 경로가 생기면 0→1에서 창이 리셋·연장된다(2026-10-14, 얼굴 미검출 환불에서 테스트로 잡힘).
  ✅ 되돌림은 "키가 있고 >0일 때만 `DECR`"을 Lua 한 번에 — 없는 키에 `DECR`하면 **TTL 없는 -1 키**가 남는다.
- ❌ 달력 기준 창(매주 월요일 리셋) → 경계에서 두 배가 샌다(주 2회인데 일·월 이틀에 4회).
  ✅ **첫 호출부터** 재면 그 창이 없고 잔여 TTL이 그대로 `Retry-After`가 된다.
- ✅ 저장소 판정 실패는 **fail-closed**(예외). fail-open이면 Redis 장애가 곧 과금 사고다.
- ✅ 429에는 **`Retry-After`를 반드시** 붙인다. 없으면 클라이언트는 계속 두드리는 수밖에 없다 → 재시도 폭풍.
- ✅ 예외를 새로 만들면 `GlobalExceptionHandler` 핸들러를 **같이** 추가할 것(#2와 같은 구조 — 없으면 500).
- ⚠️ 라이브러리(Bucket4j 등)를 들이기 전에 전이 의존을 확인할 것 — 이 저장소는 Jackson 2 오염에 두 번 당했다(#14·#14a).
  카운터 하나면 Redis로 직접 짜는 게 싸다.
- ⚠️ **동시성 테스트 없이는 검증되지 않는다.** 순차 호출만 보면 "읽고 나서 올리는" 구현도 통과한다.
- ⚠️ **제한 테스트는 클래스 단위로 격리할 것** — 같은 Redis·같은 `127.0.0.1`을 공유하므로 버킷을 소진하는
  테스트가 같은 클래스의 다른 테스트를 엉뚱한 429로 깨뜨린다.
- 🔴 **IP를 키로 쓴다면 프록시 전환과 한 묶음이다.** `X-Forwarded-For`를 직접 읽으면(앞단에 프록시가 없을 때)
  **헤더 위조로 제한이 무력화**되고, 프록시를 붙였는데 `server.forward-headers-strategy`를 안 켜면
  모든 요청의 `getRemoteAddr()`가 **프록시 IP 하나**가 되어 전 사용자가 한 버킷을 공유한다.
  ✅ `getRemoteAddr()`만 쓰고, 프록시 도입 시 그 프로퍼티를 켠다(코드는 안 바뀐다).
- ⚠️ **모바일 유입에서 IP는 약한 식별자다** — 캐리어 NAT 뒤 수천 명이 한 IP를 공유한다. IP 한도는 넉넉히 두고
  실제 방어는 신원(userId) 기준 한도가 맡게 할 것.
- 근거/상세: `.dev/learnings/boot4-role-authority-and-403.md` #8·#9 (2026-08-04).

## 17. 외부 API 실패를 HTTP 상태코드만으로 분류하지 말 것 — 본문을 봐야 한다
- AILabTools는 **얼굴 미검출을 HTTP 200 본문이 아니라 422**로, 형식 거절을 **400**으로 준다.
  이걸 `default -> ANALYZER_UNAVAILABLE(503)`로 흘리면 **"서비스가 불안정해요"**라고 안내되어
  사용자가 **같은 사진으로 재시도만 반복**한다. 사용자가 고칠 수 있는 문제는 400 계열로 내려야 한다.
- ✅ 4xx 중 "내용/형식 거절"(400·422)은 본문 문자열로 판별해 `NO_FACE`/`BAD_IMAGE`로 가른다.
- ⚠️ 에러 본문은 **성공 응답과 스키마가 다르다.** DTO로 파싱하려 들지 말 것 —
  거기서 또 예외가 나면 원인 분류 자체가 무너진다. 문자열 검사로 충분하다.
- ⚠️ AILabTools는 **JPEG/JPG만 받는다.** canvas 캡처를 PNG로 보내면 400이다(`toBlob(..., "image/jpeg")`).

## 18. `@AssertTrue`는 **null을 통과시킨다** — 필수 동의 체크박스는 `@NotNull`을 같이 붙일 것
- Bean Validation 규약상 **null은 항상 valid**다. 그래서 `@AssertTrue`만 붙은 필드는
  **그 필드를 아예 빼고 보낸 요청이 그대로 통과한다.** 동의·약관 같은 필수 항목이면 그게 곧 구멍이다.
- ✅ `@NotNull` + `@AssertTrue`를 함께. 타입도 primitive `boolean`이 아니라 래퍼 **`Boolean`**으로 받는다 —
  primitive면 누락이 조용히 `false`가 되어 "안 보냄"과 "거부함"을 구분할 수 없다.
- ⚠️ **`false` 케이스만 테스트하면 절대 안 잡힌다.** false는 어차피 400이 난다. 화면은 체크박스를 강제하니
  정상으로 보이고, **필드를 생략한 API 직접 호출로만 뚫린다.** "필드 누락" 테스트를 따로 쓸 것.
- ✅ 동의는 **기록이 목적**이다. 검증만 걸고 저장을 안 하면 "동작하는데 아무것도 안 남는" 상태가 된다.
  DB에 값이 실제로 들어갔는지까지 보는 통합 테스트를 쓴다(매핑 한 줄만 빠뜨려도 그렇게 된다).
- ✅ 저장은 boolean 말고 **시각**(`age_confirmed_at`)으로. 신규 행은 어차피 늘 `true`라 boolean은 정보량이 없고,
  시각이면 "약관 개정 후 재동의 대상" 같은 질의가 공짜로 따라온다.
- ⚠️ 그 컬럼은 **nullable이어야 한다.** 이 앱은 `ddl-auto=update`라, `nullable=false`로 두면 기존 행 때문에
  `ALTER TABLE ... SET NOT NULL`이 실패해 **기동이 깨진다.** null = "이 항목 생기기 전에 가입한 사용자".
- 근거: 2026-07-27 SEOUL 만 14세 확인 도입. 실측으로 필드 누락 400·false 400·true 저장까지 확인.

## 19. 피부 지표는 **변별력**과 **재현성**을 따로 재라 — 한쪽만 통과한 지표를 쓰면 안 된다
- **변별력** = 사람 A와 B를 구분하나(서로 다른 얼굴 대조). **재현성** = 같은 사람을 다시 찍어도 같은 값인가(같은 얼굴 반복 촬영).
  **두 축은 독립이고, 촬영 규격을 고정해도 변별력 문제는 안 고쳐진다.** 변별력만 보고 "사용 가능" 판정을 내리면
  재분석 때마다 "좋아졌다/나빠졌다"는 **거짓 신호**가 사용자에게 나간다.
- 🔴 실제로 뒤집힌 사례: 블랙헤드는 변별력 검증(48건)을 통과해 "원본 3단계로 사용 가능"이었는데,
  같은 폰·같은 1분·같은 정면 프레이밍에서 `blackhead_count` **65 vs 13(오차 80%)** → **3단계로 뭉개도 "많음/적음"으로 갈려** 사용 불가.
- ⚠️ **검출값이 흔들리는데 점수가 안 흔들리면 "안정"이 아니라 "압축"이다.** 모공은 원본 개수 35% 오차에도 점수 Δ3다.
  → 점수는 쓰되 부위별 원본 개수는 쓰지 말 것. `rough_score`도 원본 34% 변동을 2점으로 뭉갠다.
- ⚠️ **좁은 자연 변동폭에서 상관계수를 재고 "점수 고장"이라 결론짓지 말 것.** 홍조를 ρ=-0.26으로 폐기 판정했다가 뒤집었다
  (`red_spot_area` 실측폭이 0.047~0.085로 너무 좁았다). **의도적 용량-반응 실험 > 자연 변동 상관.**
- ✅ 촬영 게이트를 코드에 넣는다: `image_quality.face_ratio`·`face_orientation`은 응답에 이미 온다.
  멀리 찍으면 **검출이 실패하고 그게 곧 고득점이 된다**(`face_ratio` vs `wrinkle_score` ρ=**-1.00**, `total_score` -0.94).
- 🔴 **얼굴 박스 한 변 400px 미만은 우리가 직접 반려할 것.** 벤더 권장 최소치가 400px인데
  **해상도 부족을 알려주는 에러 코드가 없다**(벤더 확인 2026-08-01) → 미달이어도 그럴듯한 점수가 그냥 돌아온다.
  ✅ 응답 최상위 `face_rectangle`(`width`/`height`)로 직접 잰다. 비율(`face_ratio`)만 보면 **저해상도 원본에서 통과해 버린다.**
- ✅ 촬영 안내에 넣을 벤더 공식 조건: **플래시 금지**(정반사가 유분·블랙헤드·모공을 망친다) ·
  색온도 **5000~6500K**(4000K 이하 웜, 7000K 이상 쿨 회피) · 부드러운 정면광 · 측광/역광/강한 그림자 회피.
- ⚠️ **같은 각도로 여러 장 찍어 평균 내지 말 것**(벤더 비권장). 반면 **부위 커버리지가 목적이면 정면 + 좌우 45° yaw 3뷰**는 벤더 권장이다.
  둘은 다른 얘기다 — 섞지 말 것.
- ⚠️ **"1회 1장"이라고 단정하지 말 것.** 요청 파라미터에 `left_side_image`·`right_side_image`(둘 다 선택)가 있어
  **한 요청에 3장까지** 보낸다. 우리 코드가 `image` 하나만 보내는 것과 API가 하나만 받는 것은 다른 얘기다.
- ⚠️ 단 측면 이미지는 **기존 부위별 필드를 보강하지 않는다.** `left_side_result`/`right_side_result`라는 **별도 구조**로 오고
  (`return_side_results=jawline_info`를 같이 보내야 함), `oily_intensity.left_cheek.*` 같은 값은 여전히 **정면 이미지에서** 계산된다.
  → "측면을 붙이면 한쪽 뺨 미측정이 해결된다"고 가정하지 말 것. 실측으로 확인할 것.
- 🔴 측면 결과에도 `mole`·`brown_spot`이 따로 온다. **색소 지표(개수 합산)에 측면분을 넣을지 말지를 먼저 못 박을 것** —
  사용자마다 측면 업로드 여부가 다르면 **개수 기반 백분위가 통째로 오염된다**(측면을 올린 사람이 자동으로 "색소 많음").
- ⚠️ 측면을 도입하면 정면 기준 `face_orientation` 게이트에 **측면 사진이 자기 게이트에 걸린다** → 뷰별로 게이트를 따로 걸어야 한다.
- ⚠️ **다중 이미지 요청의 과금 단위가 문서에 없다.** 1요청 1건인지 이미지 수만큼인지 미확인 — 도입 전 실측할 것.
- ⚠️ **"몇 점 차이부터 진짜 변화인가"는 벤더가 안 준다.** 지표별 노이즈 플로어·재현 범위를 제공하지 않는다고 명시 회신했다(2026-08-01).
  회차 간 "좋아졌어요/나빠졌어요"를 띄우려면 그 임계값을 **우리가 실측으로 정해야 한다.** 임계값 없이 표시하면 노이즈가 그대로 사용자에게 나간다.
- 근거/상세: `.dev/learnings/ailabtools-shot-condition-reproducibility.md` (2026-07-28, 같은 얼굴 6각도 실측).

## 20. compose `:?` 에러 메시지에 **"콜론+공백"을 넣지 말 것** — YAML 파싱이 깨진다
- `image: repo:${TAG:?.env에 지정할 것 (예: sha-abc1234)}` 처럼 메시지에 `: `가 들어가면
  YAML이 그 자리를 매핑으로 읽는다 → `mapping values are not allowed in this context`.
- ✅ 값 전체를 따옴표로 감싸거나(`image: "repo:${TAG:?...}"`) 메시지에서 `: `를 뺀다.
- 🔴 **증상이 원인을 안 가리킨다.** compose가 YAML 단계에서 먼저 죽으므로 `:?` 자체는 실행되지도 않는데,
  "변수 미설정 시 멈추나"를 테스트하면 **멈추긴 멈춰서 통과한 것처럼 보인다.**
  ✅ 미설정 케이스만 보지 말고 **값을 채운 케이스가 통과하는지도** 반드시 같이 확인할 것(2026-08-07 실제로 이렇게 놓칠 뻔했다).

## 21. 운영 이미지 태그에 `latest`를 쓰지 말 것 — 기본값(`:-latest`)도 두지 말 것
- 배포하는 **그 순간의 내용은 `sha-<7자리>`와 완전히 같다.** 그래서 "차이 없다"고 착각하기 쉽다.
  차이는 **그 이름을 나중에 다시 읽을 때** 생긴다: 롤백 대상을 부를 이름이 없고, "지금 뜬 게 어느 커밋인가"에
  답할 수 없고, 인스턴스를 다시 만들면 검증된 조합이 재현되지 않는다.
- ❌ `${API_IMAGE_TAG:-latest}` — 줄 하나 빠지면 조용히 latest로 돌아간다. 사고는 항상 그 줄이 빠진 채로 난다.
  ✅ `${API_IMAGE_TAG:?...}`로 **기동 전에 멈추게** 한다(이 저장소가 `JWT_SECRET`에 쓰는 방식과 동일).
- ⚠️ 자동 배포를 붙이면 latest의 비용이 커진다 — `pull`이 주기적으로 도니 **머지 즉시 무기록 운영 반영**이 된다.
  SHA로 두면 `.env` 한 줄이 배포 버튼이 되어 "자동으로 누를지, 사람이 누를지"를 고를 수 있다.
- ⚠️ **형제 저장소가 올리는 이미지(admin)가 가장 위험하다** — 우리도 모르는 사이 latest가 바뀐다.
- 🔴 **태그를 "그 경로를 건드린 마지막 커밋"으로 계산한다면, 그 경로가 사라질 때 값이 얼어붙는다**
  (`git log -1 -- api-server/`). 디렉터리를 지운 커밋이 계속 반환되고 이후엔 갱신되지 않는다.
  `[ -n "$SHORT" ]` 같은 **빈 값 가드는 이걸 못 잡는다** → 배포가 오류 없이 **영원히 옛 이미지를 pull** 한다.
  이 항목의 반대 방향이다(이름의 뜻이 바뀌는 게 아니라 **얼어붙는다**).
  ✅ 서비스 디렉터리를 옮기거나 지우는 변경에는 **태그 계산 경로 수정을 같은 커밋에** 넣을 것.
  대상: `deploy/deploy.sh`, `.github/workflows/deploy.yml`. (2026-09-01, 006 분리에서 확인.)

## 23. 컨테이너 healthcheck는 `localhost` 말고 `127.0.0.1`로 쓸 것
- alpine(musl)에서 `localhost`가 **`::1`(IPv6)로 먼저 풀리는데** 서버가 IPv4에만 바인딩돼 있으면
  `connection refused`가 난다. busybox `wget`은 폴백하지 않는다(curl은 폴백한다 — 그래서 이미지를
  바꾸는 순간 조용히 재발한다). 2026-08-09 Next 컨테이너에서 실측.
- ⚠️ 리다이렉트를 주는 경로를 헬스체크로 쓸 땐 `wget -q --spider`를 쓸 것(307을 성공으로 처리한다).

## 23b. Next.js의 `rewrites()` 목적지는 **빌드 시점에 구워진다** — 런타임 환경변수가 아니다
- `next.config.ts`에서 `process.env.API_SERVER_URL`을 읽어 `rewrites()`에 넣어도, 그 결과는
  `next build` 때 **`.next/routes-manifest.json`에 직렬화**된다. 컨테이너/호스팅에서 환경변수를
  바꿔도 **반영되지 않는다.** ✅ Docker면 `ARG`로 받아 빌드에 넣는다. ✅ 확인은 산출물을 직접 열어본다:
  `jq '.rewrites' .next/routes-manifest.json`.
- ✅ 이 구조를 유지하면(브라우저 → 프론트 서버 → API) **CORS가 성립하지 않는다.** 프론트 코드가
  `NEXT_PUBLIC_*` 절대 URL로 API를 직접 부르게 바꾸는 순간 CORS 설정이 필요해진다.

## 26. 스키마는 **Flyway(`db/migration/V*.sql`)가 유일한 출처**다 — 엔티티만 고치면 CI에서 막힌다
- `ddl-auto`가 환경마다 다르다: 로컬 **`update`**(기본값) · 테스트 **`validate`** · 운영 **`validate`**.
- 🔴 **`TestcontainersConfiguration`의 `validate`를 `update`/`create-drop`으로 되돌리지 말 것.**
  거기가 마이그레이션이 검증되는 **유일한 지점**이다. 되돌리면 스키마를 엔티티에서 만들게 되어
  **마이그레이션이 틀려도 테스트가 통과**하고, CI 초록불인 채 운영에서만 터진다(#24가 그렇게 뚫렸다).
- ⚠️ 로컬이 `update`라 **마이그레이션을 안 써도 로컬은 돌아간다.** 빠뜨리면 CI에서 잡힌다 — 의도된 관문이다.
- ⚠️ 이미 **적용된** 마이그레이션 파일은 고치지 말 것(체크섬 불일치). 새 `V*.sql`을 쌓는다.
  단 "아직 어디에서도 성공한 적 없는" 파일은 예외다.
- ⚠️ Postgres는 **`ADD CONSTRAINT`에 `IF NOT EXISTS`가 없다**(`CREATE TABLE`·`CREATE INDEX`와 다르다).
  기존 스키마에도 적용될 수 있는 마이그레이션이면 `DO $$ ... pg_constraint 조회 ... $$`로 감쌀 것.
  ✅ **멱등성은 "같은 DB에 두 번 적용"으로 확인한다.** 말로 넘기면 배포에서 터진다(2026-08-10 실측).
- ⚠️ 상품 테이블 6개는 **소유자가 둘**이다(`postgres-init/*.sh`가 Flyway보다 먼저 만든다).
  그래서 V1이 `CREATE TABLE IF NOT EXISTS`이고 `baseline-version=0`이다(0이 아니면 V1이 건너뛰어진다).
- 근거: 2026-08-10 전환. 상세는 `.dev/task-logs/2026-08-10-deploy-incident.md`.

## 24. `@Enumerated(STRING)` 필드를 **String으로 바꾸면** 옛 CHECK 제약이 DB에 남아 **기동이 깨진다**
- `ddl-auto=update`는 **추가만 하고 제거하지 않는다.** enum을 없애 String으로 바꿔도
  `CHECK (question_key = ANY (ARRAY['AVOIDANCE','CONCERN']))`가 그대로 남는다.
- 🔴 그 상태에서 **시드(`ApplicationRunner`)가 새 값을 insert하면 DB가 거부** → 예외 →
  **스프링 기동 실패** → healthcheck 미통과 → `deploy.sh` 자동 롤백.
  `on conflict ... do nothing`은 **도움이 안 된다** — CHECK 위반은 충돌 처리와 무관한 에러다.
- ⚠️ **로컬·CI에서는 절대 안 잡힌다.** Testcontainers는 빈 DB에서 시작해 새 스키마를 만들므로
  낡은 제약이 존재하지 않는다. 테스트 195개가 전부 통과해도 운영에서만 터진다.
- ⚠️ 증상이 원인을 안 가리킨다: 배포가 "실패"로만 보이고, 롤백이 컨테이너를 지워 로그도 사라진다.
- ✅ 진단: `SELECT conrelid::regclass, conname, pg_get_constraintdef(oid) FROM pg_constraint WHERE contype='c';`
- ✅ 조치: 낡은 제약만 `ALTER TABLE ... DROP CONSTRAINT IF EXISTS ...`. 아직 enum인 컬럼의 제약은 남길 것.
- ✅ **enum→String 전환을 계획할 때 제약 제거를 같은 작업에 포함**할 것(코드만 바꾸면 절반이다).
- 근거: 2026-08-10, `#28`(설문 개편) 배포가 이틀간 실패. `#16c`의 CHECK 함정이 다른 경로로 재발한 것.

## 25. GitHub Actions에서 `aws ssm wait command-executed`를 쓰지 말 것 (100초 고정)
- 웨이터가 **5초 × 20회 = 100초**에서 포기하고 **그 값은 CLI로 바꿀 수 없다.**
  배포가 100초를 넘기면 EC2에서는 정상 진행 중인데 워크플로만 `InProgress` 상태로 **실패 처리**한다.
- 🔴 그 시점 `StandardOutputContent`는 **비어 있다**(명령이 끝나야 채워진다) → "실패했다는데 로그가 없다"가 되어
  원인을 워크플로가 아니라 앱에서 찾게 된다.
- ⚠️ **같은 태그를 재배포할 때는 안 걸린다**(pull이 즉시 끝난다) → 진짜 이미지 교체가 처음 일어날 때 터진다.
- ✅ `get-command-invocation`으로 직접 폴링해 종료 상태(`Success`/`Failed`/`Cancelled`/`TimedOut`)를 기다릴 것.

## 27. actuator를 열 때는 **경로가 아니라 포트로** 가를 것 (2026-08-12)
- ❌ `requestMatchers("/actuator/**").permitAll()` → **앱 포트(8080)에서도 열린다.** 그 포트는 Caddy가
  인터넷에 프록시하는 문이라, 엔드포인트 목록·힙·GC·커넥션풀이 그대로 나간다.
  ✅ `management.server.port`를 앱 포트와 분리하고, 전용 `SecurityFilterChain`을
  **`request.getLocalPort()` 비교**로 매칭한다(`@Order(1)`). 매칭 조건 자체가 "프록시가 닿지 않는 문"이 된다.
- 🔴 그 체인에 **`port > 0` 가드를 반드시** 넣을 것. 관리 포트를 끄면(`-1`) `getLocalPort()`가 -1인 요청과
  우연히 같아져 **앱 요청 전체가 permitAll**이 되는데, 인증이 통째로 무력화된 채 **테스트는 초록불**이다(#11과 같은 부류).
- 🔴 두 포트가 **같으면 기동을 실패**시킬 것. 설정 한 줄이 전 API를 익명에 여는 경로다 — 런타임에 발견되면 늦다.
- ⚠️ `@Value("${management.server.port}")`를 그대로 쓰면 **`=0`(랜덤 할당)에서 틀린다.** 설정값은 0인데 실제 포트는
  다른 값이라 비교가 영영 실패해 **지표가 401로 막힌다.** ✅ Boot가 기동 후 채우는 **`local.management.port`를 우선**할 것.
  (실제로 이 순서로 뒤집혔다 — 고정 포트만 봤으면 못 잡았다.)
- ⚠️ 노출 목록(`management.endpoints.web.exposure.include`)에 **`env`·`configprops`·`heapdump`를 넣지 말 것** —
  각각 `JWT_SECRET`·DB 비밀번호·힙 전체가 나간다. 관리 포트에서도 닫아둘 것.
- ⚠️ 컨테이너 healthcheck로 쓸 거면 **반드시 `/actuator/health/liveness`**. 기본 `/actuator/health`는 DB·Redis
  상태를 포함해서 **Redis가 잠깐 흔들리면 멀쩡한 배포가 롤백된다**(`deploy.sh`가 healthcheck로 성공을 판정한다).
- ✅ 검증은 **두 방향을 모두** 볼 것. "앱 포트에서 막히나"만 보면 **관리 포트에서도 안 열린** 상태가 통과하고
  (Prometheus가 아무것도 못 긁는데 초록불), "관리 포트에서 열리나"만 보면 앱 포트 노출을 놓친다.
  포트 개념이 없는 `@SpringBootTest(MOCK)`로는 성립하지 않는다 — `RANDOM_PORT`가 필요하다.
- 근거: `ActuatorPortSeparationTest`. Boot 4에서 `spring-boot-starter-actuator`는
  `spring-boot-starter-micrometer-metrics`를 이미 포함하고, `micrometer-registry-prometheus`는
  **Jackson 2를 끌고 오지 않는다**(runtimeClasspath before/after 동일 — #14·#14a의 그 함정 없음).

## 36. 게이트웨이를 붙일 때 (2026-09-03, 006 Phase 3)

- 🔴 **라우팅 테스트가 아무것도 지키지 못할 수 있다.** 설정 프로퍼티를 테스트가 그대로 읽는 구조면
  (`spring.cloud.gateway.server.webmvc.routes[N].id` 를 쓰고 같은 키를 읽는 식),
  **접두사가 통째로 틀려 라우트가 하나도 등록되지 않아도 통과한다.** 매칭 실패는 404 인데
  공개 경로 테스트의 판정 기준이 "401 이 아님"이면 404 도 통과하기 때문이다.
  ✅ 하류 **스텁 서버를 띄워 "거기까지 도달했는가"** 를 보는 테스트를 따로 둘 것.
  ✅ 그 테스트에 이빨이 있는지는 **접두사를 일부러 깨뜨려** 확인한다(실측: 깨자 10건 실패).
- 🔴 **`SecurityConfig` 가 필터를 주입받고, 그 필터가 같은 클래스의 `JwtDecoder` 빈을 쓰면 순환 참조다**
  — "설정 → 필터 → 같은 설정"으로 돌아 `BeanCurrentlyInCreationException` 으로 **기동이 죽는다.**
  ✅ 검증기(`JwtDecoder`) 설정을 별도 `@Configuration` 으로 뗄 것.
- ⚠️ 게이트웨이의 catch-all advice 에도 **`@Order(LOWEST_PRECEDENCE)`** 를 걸 것 — 없으면 라우트 없음(404)·
  하류 도달 실패(503)까지 전부 500 이 된다(#32 와 같은 구조).
- ⚠️ **공통 모듈의 `CommonExceptionHandler` 를 게이트웨이가 재사용하지 말 것** — 그쪽은 본문을 받는 API 를
  전제한다(검증 실패·파트 누락). 공유되는 것은 핸들러가 아니라 **응답 형식 계약**이다(#34).
- 🔴 **게이트웨이는 보안 경계가 아니다.** 실제 경계는 각 서비스의 `SecurityConfig` 다. 게이트웨이 공개 목록이
  틀려도 서비스가 막지만, **서비스에만 공개 경로를 추가하고 게이트웨이를 빠뜨리면** 그 경로가 401 로 막힌다
  (증상: 서비스에 직접 부르면 되는데 게이트웨이를 거치면 안 된다).
- 🔴 **앱 포트를 닫는 변경(폴백 제거)은 맨 마지막에, 별도 커밋으로.** 게이트웨이와 기존 직결 경로를
  **나란히 열어 두고** 기준 응답과 대조해야 "게이트웨이 때문인가 배포 설정 때문인가"를 가릴 수 있다.
- 🔴 **게이트웨이 테스트에 하류 주소의 "기본값"을 남겨두지 말 것 — 로컬에 그 서비스가 떠 있으면 깨진다.**
  라우트가 `${GATEWAY_IDENTITY_URI:http://localhost:8083}` 처럼 기본값을 가지면, 로컬 compose 를 띄워둔
  사람의 테스트는 **진짜 하류로 프록시된다.** 유효한 토큰이 게이트웨이를 통과한 뒤 하류가 401 을 주면
  "게이트웨이가 유효한 토큰을 막았다"로 보인다(2026-09-07, `GatewayErrorFormatTest` 실측).
  ⚠️ **CI 는 초록불이다** — 거기선 그 포트에 아무것도 없어 연결 거부(503)가 난다. **로컬에서만** 깨진다.
  ✅ "게이트웨이가 스스로 만드는 응답"을 보는 테스트는 하류 주소를 **닿을 수 없는 값으로 고정**한다
  (스텁을 띄우는 라우팅 도달 테스트와 목적이 정반대다 — 섞지 말 것).
  ⚠️ 이 증상은 자바 버전·의존성 변경 직후에 나오면 **그쪽을 의심하게 만든다.** `git stash` 로 변경을 빼고
  같은 실패가 나는지부터 볼 것.
- ⚠️ 프론트가 보는 포트를 **게이트웨이가 승계**해야 프론트 무수정이 성립한다. 검증 기간에는 임시 포트를 쓰되
  최종 전환에서 그 자리를 넘겨받을 것.

## 37. 모노레포 Dockerfile — `COPY` 하나가 의존성 캐시를 통째로 날린다 (2026-09-03)

- 🔴 **`settings.gradle.kts` 에 등재된 프로젝트는 디렉터리가 없으면 설정 단계에서 죽는다**(#30). 그래서
  `COPY services ./services` 로 통째 복사하기 쉬운데, **그러면 남의 모듈 소스 한 줄에도 그 이미지의
  의존성 레이어가 무효화된다**(~49초 재다운로드). `CLAUDE.md` 같은 문서도 마찬가지다.
  ✅ 필요한 건 소스가 아니라 **디렉터리의 존재**뿐이다 — **빈 디렉터리면 통과한다**(실측 확인).
- 🔴 **"COPY 한 뒤 같은 스테이지에서 `RUN rm` 으로 지우기"는 안 통한다.** COPY 레이어 자체가 캐시 키라
  뒤에 지워도 무효화가 이미 확정된 뒤다. **별도 스테이지 + `COPY --from`** 이어야 한다 —
  BuildKit 이 그 경우에만 **꺼내오는 파일들의 내용 해시**로 판정하기 때문이다.
  ✅ 1단계에서 `src` 트리를 지우고 **`-type f` 로 파일만** 지운다(디렉터리는 남겨야 한다).
     남길 것: `gradlew(.bat)` · `gradle/**` · `*.gradle.kts` · `gradle.properties`.
- ⚠️ 1단계의 `COPY . .` 는 **매번 다시 돈다 — 그게 정상이다.** 거기서 캐시를 노리는 게 아니라
  **캐시가 판정되는 지점을 옮기는 것**이 목적이다. 실측: 1단계 ~1.2초 vs 지키는 의존성 레이어 ~49초.
- ⚠️ 그 1.2초는 **`.dockerignore` 덕분이다**(컨텍스트 1.01MB). 거기서 `build/` 를 빼면 수십 배가 된다.
- ⚠️ **필터가 allowlist 라 새 빌드 입력 파일이 생기면 조용히 지워진다** — 버전 카탈로그
  (`gradle/libs.versions.toml`)나 `gradle.properties` 를 도입하면 필터에 포함됐는지 확인할 것.
  증상은 "로컬은 되는데 이미지 빌드만 이상하다"가 된다.
- ⚠️ Dockerfile 에는 **include 가 없다** — 1·2단계가 서비스 수만큼 복붙된다. 한 곳을 고치면 나머지도
  같이 고칠 것(루트 Dockerfile 하나 + `ARG` 로 합치는 안은 동작은 하나, 서비스가 적을 땐 간접화 비용이 크다).
- 🔴 Docker 안에서는 **`bootJar` 만 돌릴 것.** `build`/`assemble` 은 `*-plain.jar` 를 하나 더 만들어
  `COPY .../libs/*.jar app.jar` 글로브가 둘을 매치하고 "last argument is not a directory" 로 실패한다.
- 🔴 **`.dockerignore` 의 `**/out/` 이 소스 패키지 `out` 까지 뺀다**(헥사고날 `application/port/out`·`adapter/out`).
  `.gitignore` 에는 `!**/src/main/**/out/` 예외가 있어 커밋은 멀쩡하고 로컬·CI 컴파일도 통과하는데,
  **이미지 빌드에서만** `package ...port.out does not exist` 로 죽는다(2026-09-17). ✅ 두 파일의 예외를 같이 유지할 것.
- ✅ 검증법: 무관한 파일을 고쳐 재빌드해 **의존성 레이어가 `CACHED` 인지**, 그리고 자기 소스를 고쳐
  **`bootJar` 는 다시 도는지**를 둘 다 본다. 한쪽만 보면 "항상 캐시 적중"인 무의미한 결과를 못 가른다.

## 22. AWS 계정 ID를 로컬 `aws` CLI에서 읽지 말 것 — 그리고 틀렸다면 **한 군데가 아니다**
- 🔴 이 저장소의 로컬 자격증명은 **EC2가 있는 계정이 아니다.** `aws sts get-caller-identity`로 얻은 값을
  IAM 정책에 박으면 틀린다. 계정 ID는 콘솔 또는 EC2의 IMDS에서 확인할 것
  (EC2엔 `aws` CLI가 없다 — `/latest/dynamic/instance-identity/document`를 curl로 읽는다).
- 🔴 **같은 오답이 여러 자리에 복사돼 있다고 가정할 것.** 실측 사례: 역할 신뢰 정책 · 권한 정책 ·
  **GitHub 시크릿의 역할 ARN** 세 곳(2026-08-08, 배포 4번 실패).
  한 곳을 고쳐도 오류 메시지가 **한 글자도 안 바뀌므로** "고쳤는데 왜 그대로지"가 반복된다.
- ⚠️ `sts:AssumeRoleWithWebIdentity` 실패는 AWS가 **어느 조건이 틀렸는지 알려주지 않는다.**
  신뢰정책 `sub`부터 의심하기 쉬운데, 계정 ID·역할명·시크릿 값도 똑같은 증상을 낸다.
- ⚠️ GitHub 시크릿은 **읽을 수 없다** → 확인이 아니라 덮어쓰기로만 해결된다. 단 역할명을 추측해서
  덮으면 원래 값이 사라진 채 또 틀린다. 콘솔에서 ARN 전문을 받아 그대로 넣을 것.

## 28. compose `command:`의 불리언 플래그에 `=false`를 붙이지 말 것 — 컨테이너 안 파서에서 깨진다 (2026-08-13)
- ❌ `- '--web.enable-lifecycle=false'` → Prometheus가 `Error parsing command line arguments: unexpected false`로
  **기동 실패**. kingpin(Go)의 불리언 플래그는 **값을 받지 않는다.** `--web.enable-lifecycle`까지만 소비하고
  `=` 뒤의 `false`가 갈 곳을 잃어 위치 인자로 남는다.
- ✅ **끄려면 그 줄을 지운다.** `--web.enable-lifecycle`은 **켜는** 스위치이고 기본값이 이미 꺼짐이다.
  명시하고 싶으면 kingpin 부정형(`--no-<flag>`)이지, `=false`가 아니다.
- 🔴 **아무것도 안 끄는 줄이 서비스를 죽인다.** 보안을 위해 넣었는데 실효는 0이고 가용성만 깎았다.
  "안전하게 명시해두자"는 판단이 정확히 반대 결과를 냈다.
- ⚠️ **세 단계가 전부 정상으로 보여서 원인을 두 번 헛짚는다.** YAML도 맞고(따옴표로 한 토큰),
  `docker compose config`도 한 줄로 나오고, `docker inspect --format '{{json .Config.Cmd}}'`도
  단일 토큰으로 나온다. **깨지는 곳은 컨테이너 안 파서**라 바깥 도구로는 안 보인다.
  → 이 증상에서 compose 파일·argv를 의심하지 말고 **컨테이너 로그를 먼저 읽을 것**.
- ⚠️ `restart: unless-stopped`라 **조용히 재시작만 반복한다.** `up -d`는 `Started`를 찍고 성공한 것처럼 보인다.
  `docker compose ps`의 상태나 로그를 보기 전엔 안 뜬 걸 모른다.
- ⚠️ 관측 스택은 `deploy.sh`의 `SERVICES` 배열 밖이라 **배포가 실패로 알려주지도 않는다**
  (배열에 넣지 않는 것 자체는 맞는 설계다 — 넣으면 Grafana가 안 떴다고 api-server가 롤백된다).
  최초 1회 수동 기동 뒤 **로그와 `/targets`를 반드시 눈으로 확인**할 것.
- ✅ 일반화: **다른 언어로 짠 컨테이너의 플래그 문법을 셸/compose 감각으로 추측하지 말 것.**
  Go(kingpin·pflag)·Java·busybox가 각각 다르다. 애매하면 `docker run --rm <image> --help`로 먼저 확인한다.
- 근거: 2026-08-13, `prom/prometheus:v3.1.0`. 관측 스택 도입(2026-08-12) 이후 Prometheus가 하루 넘게
  재시작 루프였고 `.env`의 `GRAFANA_ADMIN_PASSWORD` 누락(#20 계열)과 겹쳐 원인 추적이 늦어졌다.

## 29. "그런 코드는 없다"고 답하기 전에 **origin/main → 전 브랜치 → 조직의 다른 저장소** 순으로 볼 것
- 🔴 **로컬 워킹트리는 기능 브랜치이고 main보다 뒤처져 있다.** 워킹트리만 grep하고 "없다"고 단정하면,
  실제로는 main에 있거나 아직 안 받은 커밋에 있다. 조사 결론이 통째로 뒤집힌다.
- ✅ 순서대로 확인한다:
  ```bash
  git fetch origin main --quiet
  git grep -ril "<패턴>" origin/main -- .                                   # ① main
  for b in $(git branch -r | grep -v HEAD); do git grep -ril "<패턴>" "$b"; done   # ② 전 원격 브랜치
  gh repo list <org> --limit 30                                            # ③ 조직의 다른 저장소
  ```
- 🔴 **이 저장소에 없다 ≠ 존재하지 않는다.** 조직에 저장소가 여러 개고 서로 다른 언어·런타임이다.
  기능이 "코드에 있다"는 말을 들었는데 안 보이면, 그건 대개 **다른 저장소**다. `gh repo list`부터 볼 것.
- ⚠️ 저장소에 **결과 파일만 커밋돼 있는 경우**를 "로직이 없다"로 오해하지 말 것
  (CSV·JSON 산출물만 있고 생성 코드는 다른 저장소에 있는 형태). 산출물을 보면 생성자를 찾아 나설 것.
- ⚠️ 파일 하나를 인용할 때도 마찬가지다 — 워킹트리 기준 줄 번호·내용이 main과 다를 수 있다.

## 30. 멀티 모듈로 쪼갤 때 한꺼번에 물리는 것들 (2026-09-01, 006 분리)

- 🔴 **`./gradlew test`가 BUILD SUCCESSFUL인데 아무것도 안 돌 수 있다.** 이전 빌드 산출물 때문에 test 태스크가
  **UP-TO-DATE로 건너뛰어진다.** "6 actionable tasks: 6 executed"인데 그 6개가 전부 소스 없는 새 모듈일 수 있다.
  ✅ 구조 변경 뒤엔 `./gradlew cleanTest test`, 그리고 **실제 실행을 결과 파일로 확인**:
  `find */build/test-results/test -name 'TEST-*.xml' | wc -l`.
- 🔴 **새 모듈에 `useJUnitPlatform()`이 없으면 "did not discover any tests"로 죽거나 0개가 돈다.**
  ✅ 루트 `build.gradle.kts`의 `subprojects { tasks.withType<Test> { useJUnitPlatform() } }`에 두어
  모듈이 늘 때 빠뜨릴 수 없게 한다.
- 🔴 **`compileOnly`로 선언한 의존은 그 모듈의 *테스트* 클래스패스에 안 올라온다.** "소비 서비스가 제공한다"는
  뜻이지만 자기 테스트는 스스로 제공해야 한다 → `testImplementation`을 따로 건다.
- 🔴 **`settings.gradle.kts`에 등재한 프로젝트는 디렉터리가 없으면 설정 단계에서 죽는다**
  (`Configuring project ':x' without an existing directory is not allowed`). 의존하지 않아도 그렇다.
  ⚠️ Dockerfile이 빌드 파일을 **하나씩 COPY**하면 모듈을 추가할 때마다 그 목록도 늘려야 하는데
  **두 번 연속 빠뜨렸다.** ✅ 해당 디렉터리를 통째로 COPY하는 편이 안전하다(캐시 손해보다 값싸다).
- ⚠️ **하위 패키지는 상위 패키지를 자동으로 보지 않는다.** 클래스를 하위 패키지로 내리면 상위 패키지 타입에
  대한 import가 새로 필요하다 — 이동할 때마다 컴파일이 깨졌다.
- ⚠️ **모듈마다 반복되는 `plugins` 선언을 "중복"으로 보고 지우지 말 것 — 셋이 섞여 있다.**
  ① 루트가 `apply false` 로 **버전만** 등록한 플러그인(`org.springframework.boot`)은 각 모듈의 그 한 줄이
  **"나는 배포 단위"라는 선언**이다. 루트 `subprojects` 로 올리면 라이브러리에도 `bootJar` 가 생겨 #37 이 터진다.
  ② 🔴 **`dependencyManagement { }` 블록을 쓰는 스크립트는 `io.spring.dependency-management` 를
  자기 `plugins` 블록에 유지해야 한다** — 타입 세이프 접근자는 그 경우에만 생성되고, 루트의
  `apply(plugin = ...)` 로는 안 생긴다. 지우면 **빌드 스크립트가 컴파일 실패**한다.
  ③ 나머지(`java`·`repositories`·`toolchain`)는 진짜 잔재다.
  ✅ 판정은 눈이 아니라 실측으로: `dependencies --configuration runtimeClasspath` 를 **전후로 떠서 대조**한다.
- ⚠️ **macOS(BSD) `sed`는 `s/\(A\|B\)/.../` 대체를 지원하지 않는다.** 조용히 아무것도 안 바꿔서
  "고쳤는데 왜 그대로지"가 반복된다. ✅ 클래스마다 따로 돌리거나 `python`/`perl`을 쓴다.

## 31. `docker compose build` 실패는 조용히 넘어간다 — 출력을 자르지 말 것 (2026-09-01)

- 🔴 빌드가 실패해도 **compose는 이미 떠 있는 옛 컨테이너를 그대로 둔다** → `docker ps`가 `Healthy`로 보이고
  `up`이 성공한 것처럼 끝난다. **"빌드했는데 반영이 안 된다"**로 나타난다.
- 🔴 `up -d --build ... | tail -1` 처럼 **출력을 자르면 실패 이유가 안 보인다.** 실제로 한 시간 넘게
  옛 이미지를 상대로 검증하고 있었다(그 구간의 런타임 검증은 전부 무효였다).
- ✅ 빌드는 별도로 돌려 **종료 코드를 확인**하고, 반영 여부는 **이미지 생성 시각**으로 확인한다:
  `docker image inspect <img> --format '{{.Created}}'` vs `docker inspect <ctr> --format '{{.State.StartedAt}}'`.
- ✅ 새 이미지를 확실히 태우려면 `--force-recreate`.

## 32. catch-all 예외 핸들러가 **상태코드를 가진 예외**를 삼킨다 (#2의 다른 경로, 2026-09-01)

- `@ExceptionHandler(Exception.class)`가 Spring 자신의 예외까지 잡아 전부 500으로 바꾼다. 실측 3건:
  `ResponseStatusException`(컨트롤러가 404를 **명시적으로 던지는데** 500) ·
  `NoResourceFoundException`(없는 경로 + 유효 토큰 → 500) · `HttpMediaTypeNotSupportedException`(415가 아니라 500).
- ⚠️ **없는 경로의 응답이 인증 여부에 따라 다르다**: 토큰 없으면 401(`anyRequest().authenticated()`가 먼저),
  유효 토큰이면 500. 게이트웨이가 이걸 404로 "개선"하면 기존 계약이 깨진다.
- ✅ **처리 위치: 공통 `CommonWebExceptionHandler`**(2026-09-17, 브랜치 `fix/common-error-status`) — 상속하는 모든 advice 에 자동 적용.
  `ResponseStatusException`(404→`RESOURCE_NOT_FOUND`, 그 밖 `ACCESS_DENIED`, 상태 유지) · `NoResourceFound`→404 `RESOURCE_NOT_FOUND` ·
  405 `METHOD_NOT_ALLOWED` · 415 `UNSUPPORTED_MEDIA_TYPE` · 필수 파라미터/헤더 누락→400 `INVALID_INPUT`. 구체 타입마다 핸들러(인터페이스 `ErrorResponse` 안 씀).
  🔴 **서비스 advice 에 같은 예외 핸들러를 또 만들지 말 것** — 부모·자식에 둘이면 Ambiguous 로 기동이 죽는다(#2). gateway 는 공통을 상속하지 않아 자기 것을 쓴다.
- ✅ 고치는 것은 좋으나 **응답이 바뀌는 변경**이므로, 구조 변경과 같은 커밋에 섞지 말 것 —
  "분리가 무언가를 바꿨는가"를 판정할 근거가 사라진다.

## 33. JPA 감사(`@CreatedDate`)와 "도메인→엔티티 재구성" 매핑은 충돌한다 (2026-09-01)

- `repository.save(Entity.fromDomain(domain))` 패턴은 **detached 엔티티를 매번 새로 만든다.**
  `fromDomain`이 생성 시각을 채울 수 없으므로 merge 과정에서 **메모리상 값이 null로 덮인다.**
  DB 값은 `updatable=false` 덕에 보존되지만 **`save()`가 돌려주는 객체의 생성 시각이 null**이 된다.
- ⚠️ **눈에 안 보인다.** 그 값을 응답에 싣지 않으면 아무 증상이 없다가, 나중에 노출하는 순간 터진다.
  실측은 테스트로만 잡혔다(`expected: ...T14:17:18Z but was: null`).
- ✅ 그런 매핑을 쓰는 엔티티는 **생성 시각을 도메인이 계속 들고**, 공용 상위 타입 대신 수정 시각만 자동 기록한다.
  도메인이 생성 시각을 모르는 엔티티는 상위 타입을 그대로 써도 된다.
- 🔴 `@EnableJpaAuditing`을 빠뜨리면 **상속해도 값이 조용히 null로 남는다.** 컴파일·저장 모두 성공한다 →
  테스트로만 잡힌다. 별도 `@Configuration` 클래스로 떼어 눈에 띄게 둘 것.
- ⚠️ 감사 컬럼은 **nullable로 추가**한다. 기존 행이 있는 상태에서 `not null`이면 스키마 변경이 실패한다(#18과 동형).

## 34. 서비스가 여럿이 된 뒤의 함정 (2026-09-02, 알림 서비스 신설 중)

- 🔴 **`compileOnly` 로 감춘 의존이 컴포넌트 스캔에서 되살아난다.** 공통 모듈의 빈이 조건 없는 `@Component` 면,
  그 의존을 갖지 않는 서비스가 스캔하다 **`NoClassDefFoundError` 로 기동이 죽는다**
  (실측: 헤더 모드 알림 서비스가 `NimbusTokenVerifier` 를 스캔 → `org/springframework/security/oauth2/jwt/JwtDecoder`).
  ✅ 특정 모드/스택에서만 필요한 빈은 `@ConditionalOnProperty` 로 가린다.
  **라이브러리가 스택을 강요하지 않으려고 compileOnly 를 썼는데, 빈을 조건 없이 노출하면 결국 강요하는 셈이다.**
- 🔴 **`src/test/resources/application.properties` 는 main 의 같은 파일을 통째로 가린다**(병합이 아니다).
  DB·JWT·CORS 설정이 전부 사라져 `Could not resolve placeholder` 로 죽는다. 게다가 **한 번에 하나씩 드러나서**
  고칠 때마다 다른 키로 옮겨간다. ✅ 테스트 전용 값은 **환경변수 주입**(`tasks.withType<Test> { environment(...) }`)으로.
  ⚠️ `@DynamicPropertySource` 는 **`@TestConfiguration` 안에 두면 적용되지 않는다**(테스트 클래스에서만 발견된다).
- 🔴 **`@RestControllerAdvice` 는 한 컨텍스트 안에서만 동작한다** — 서비스가 나뉘면 하나가 여러 서비스를 커버할 수 없다.
  공유되는 것은 **핸들러 인스턴스가 아니라 응답 형식 계약**이다. 도메인 무관 처리만 공통 모듈에 두고,
  도메인 예외는 **그 타입이 사는 서비스**가 갖는다.
  ⚠️ 공통 advice 에 catch-all 이 있으면 **`@Order(LOWEST_PRECEDENCE)` 를 반드시** 걸 것 — 안 그러면
  도메인 advice 보다 먼저 잡아 전부 500 이 된다.
- ⚠️ **Spring Data 리포지토리를 구현 클래스 안의 중첩 인터페이스로 두면 스캔되지 않는다**("No qualifying bean"). 별도 파일로.
- ⚠️ **`Instant` 를 `JdbcTemplate` 파라미터로 직접 넘기면 `bad SQL grammar`** 다(메시지가 원인을 안 가리킨다).
  `Timestamp.from(instant)` 로 준다.
- ⚠️ **테스트 격리를 `@Transactional` 롤백으로 하지 말 것 — 동시성 테스트가 깨진다**(실제 커밋이 필요하다).
  ✅ `@BeforeEach` 에서 `truncate`.

## 35. 중복 삽입을 **예외로** 처리하지 말 것 — 트랜잭션이 이미 죽어 있다 (2026-09-02)

- ❌ `@Transactional` 메서드 안에서 `DataIntegrityViolationException` 을 catch 하고 정상 반환 →
  커밋 시점에 **`UnexpectedRollbackException`**. 이유: 제약 위반 순간 **Postgres 가 트랜잭션을 abort** 시키고
  Spring 이 **rollback-only** 로 표시한다. **catch 는 그 뒤라 되돌릴 수 없다.**
- 🔴 **전파를 바꿔도 안 고쳐진다.** `NESTED` 는 바깥 트랜잭션이 없으면 `REQUIRED` 처럼 동작하고, 있어도
  JPA 기본값이 off 이며, **세이브포인트는 DB 만 되감고 Hibernate 영속성 컨텍스트는 오염된 채 남는다.**
  `REQUIRES_NEW` 는 되지만 **catch 를 그 트랜잭션 바깥(별도 빈)으로 빼야** 한다.
- ✅ **`INSERT ... ON CONFLICT (cols) DO NOTHING RETURNING id`**. 에러가 아니므로 abort 자체가 없고,
  `RETURNING` 이 **빈 결과인 것이 "이미 있다"** 신호다. 동시 삽입은 유일 인덱스가 잠금 지점이 되어 자동 직렬화된다.
  ⚠️ 그 컬럼 조합에 **유일 제약이 실제로 있어야** 한다(없으면
  `there is no unique or exclusion constraint matching the ON CONFLICT specification`).
  ⚠️ `DO UPDATE`(upsert)로 하지 말 것 — 이미 읽은 행의 내용·읽음 시각을 되돌린다.
- 🔴 **되돌릴 수 없는 외부 호출(푸시·결제)을 트랜잭션 안에 넣지 말 것.** 롤백되면
  "푸시는 갔는데 기록은 없는" 상태가 된다. ✅ 기록 생성(트랜잭션)과 외부 발송(트랜잭션 밖)을 단계로 나눈다.

## 38. 공통 모듈의 빈을 조건으로 가릴 때 — 무엇이 터지고 무엇이 조용한가 (2026-09-07 실측)

- 🔴 **`@ConditionalOnProperty` 는 값이 틀리면 조용히 열린다.** `matchIfMissing` 은 **속성이 없을 때만** 적용된다.
  값이 있는데 오타면 `havingValue` 가 **전부 불일치**해서 그 그룹의 빈이 **하나도 안 만들어진다.**
  실측: `app.auth.mode=tokenn` → 인증 필터 0개(주석 처리해 없앴을 때는 정상 동작).
  → **없는 값보다 틀린 값이 위험하다.** ✅ 모르는 값이면 기동을 실패시킬 것(#16e 와 같은 요구).
  ⚠️ 이걸 잡는 것은 **"막혀야 할 게 실제로 막히나"** 테스트뿐이다 — 인증이 통째로 빠지면 401 이 아니라 **200** 이다(#11).
- 🔴 **조건이 필요한지는 두 가지의 AND 다.** ① 소비자가 그 타입을 안 가질 수 있나(`compileOnly` 인가)
  **그리고** ② 그 클래스가 **타입의 로딩을 요구**하나 — 필드·생성자·`@Bean` 시그니처·`extends`.
  - **애너테이션 참조뿐이면 안 터진다**(ASM 이 못 읽는 애너테이션은 무시). 실측: `@EnableJpaAuditing` 만 있는
    빈 자동설정은 JPA 없는 서비스에서도 통과. 거기에 `@Bean` 하나를 더하자 **`NoClassDefFoundError`**.
  - ⚠️ 스택은 `SpringBootCondition` → `ReflectionUtils` 였다 — **그 `@Bean` 을 부르기 전에** 메서드를 훑다 터진다.
    "안 쓰면 괜찮겠지"는 성립하지 않는다.
  - `api`/`implementation` 으로 준 의존에 `@ConditionalOnClass` 를 다는 것은 **절대 실패하지 않는 장식**이다.
- ✅ **어느 조건을 쓸지는 "능력이냐 정책이냐"로 가른다.** 쓸 수 있나(JPA·Kafka·Redis) → `@ConditionalOnClass`.
  운영자가 고르나(인증 모드) → `@ConditionalOnProperty`.
  🔴 **정책에 `OnClass` 를 쓰지 말 것** — 전이 의존 하나가 클래스패스에 끼어들면 **아무도 의도하지 않은 채
  모드가 뒤집힌다**(이 저장소는 전이 의존에 두 번 당했다 — #14·#14a).
  🔴 **반대로 인증 빈에 `OnClass` 를 *더하지도* 말 것.** 지금은 클래스가 없으면 시끄럽게 죽는데,
  `OnClass` 를 더하면 **인증이 안 걸린 채 조용히 기동**한다. 시끄러운 실패를 침묵하는 구멍으로 바꾸는 셈이다.
- ⚠️ **`scanBasePackages` 는 기본값에 더하지 않고 대체한다.** 좁히려면 자기 패키지도 같이 적어야 한다
  (실측: `com.seoulection` → `com.seoulection.common` 으로 바꾸자 자기 빈이 사라져 테스트 6개 전부 실패).
  ⚠️ 그래서 `com.seoulection` 처럼 넓게 둔 서비스는 **앞으로 생길 모든 공통 모듈을 자동으로 빨아들인다** —
  새 공통 빈에 조건을 빠뜨리면 손대지도 않은 서비스가 죽는다.
- ✅ 새 공통 모듈은 스캔 말고 **자동설정**(`META-INF/spring/…AutoConfiguration.imports`)으로 등록하면
  그 흡입에서 벗어난다. 단 **그 빈에 `@Component` 를 붙이면 안 된다** — 스캔과 자동설정에 **이중 등록**된다.
- 근거/상세: `specs/006-gateway-msa-split/research.md` R16, `.dev/task-logs/2026-09-07.md` §7·§8.

## 39. header 모드 전환·DB 분리·로컬 초기화에서 겪은 것 (2026-09-14 실측)

- 🔴 **한 DB 에 Flyway 주인이 둘이면 이력 테이블(`flyway_schema_history`)이 겹쳐 기동이 막힌다.**
  - 다른 쪽(초기화 SQL·다른 서비스)이 테이블을 먼저 만든 새 볼륨: `Found non-empty schema(s) "public" but no schema history table`.
  - 다른 서비스의 이력이 이미 있는 볼륨: `Migration checksum mismatch for migration version 1` (버전 번호가 겹친다).
  - ✅ **DB 하나에 스키마 주인 하나**(`<주인>-db`). 부득이하게 나눠 써야 하면 `spring.flyway.table` 을 분리하고
    `baseline-on-migrate=true`·`baseline-version=0` — 단 마이그레이션이 `if not exists` 류로 멱등할 때만.
  - ⚠️ **기동 순서에 따라 안 드러난다** — 실측 통과가 우연일 수 있다. 새 볼륨 / 옛 볼륨 **복사본**(`cp -a`, 원본은 `:ro`)으로
    임시 컨테이너를 띄워 두 경우를 따로 재현할 것.
- 🔴 **백오피스(admin)에 전용 DB 를 주지 말 것** — 사본을 고치게 되어 주인 서비스는 그 수정을 영영 못 본다.
  주인의 DB 에 소비자(`ddl-auto=none`)로 붙인다(#16c). ✅ 주인의 Flyway 가 끝난 뒤 뜨게 한다: 주인에 healthcheck(liveness, #27)
  + 소비자에 `depends_on: condition: service_healthy`. 없으면 소비자의 기동 시드가 "relation does not exist" 로 죽는다.
- 🔴 **Postgres 초기화(`/docker-entrypoint-initdb.d`)는 빈 볼륨에서만 돌고, 스크립트 하나가 실패하면 초기화 전체가 멈춘다**(exit 3, Postgres 안 뜸).
  기존 볼륨에서는 절대 안 드러난다 → 초기화를 바꿨으면 **새 볼륨으로 한 번** 띄워 볼 것.
  ✅ 폴더를 통째로 마운트하지 말고 필요한 파일만. ⚠️ `.sql` 은 대상 DB 를 못 고른다(`POSTGRES_DB` 로 간다) — 골라야 하면 `.sh` 에서 `psql -d`.
- ⚠️ **`up --wait` 는 한 번 돌고 끝나는 컨테이너(exit 0)를 실패로 본다** → 재기동할 때마다 종료 코드 1.
  ✅ 다른 서비스가 그 컨테이너를 `condition: service_completed_successfully` 로 기다리게 하면 정상으로 처리된다.
- ⚠️ **DB 구성을 바꾸면 옛 볼륨을 이어 쓰는 사람이 반쯤 옮겨진 상태가 된다** — 새 DB 는 사용자 id 를 1번부터 다시 주는데
  다른 DB 에는 옛 1번의 데이터가 남아 **새 가입자가 남의 데이터를 물려받는다.** ✅ 볼륨 키 이름을 올려(`-v3`) 모두 새로 시작하게 한다.
- 🔴 **header 모드의 공개 경로: 게이트웨이는 무효 토큰을 거부하지 않고 신원 없이 넘긴다.** 하류가 이걸 "비회원"으로 흘리면
  막 만료된 회원이 401 대신 403(로그인 필요)을 받아 **프론트가 토큰 갱신을 시도하지 않는다.**
  ✅ `Authorization` 은 있는데 신원 헤더가 없으면 401. ⚠️ 한계: 게이트웨이의 Redis 장애도 이 경로에서는 401 로 보인다.
- 🔴 **`HttpServletRequestWrapper` 로 헤더를 감출 때 `getHeader`·`getHeaders`·`getHeaderNames` 만 막으면 새어 나간다** —
  `getIntHeader`·`getDateHeader` 는 오버라이드한 `getHeader` 를 거치지 않고 원본에 직접 위임한다.
- ⚠️ 신원 헤더는 **이름 목록이 아니라 접두사로** 지울 것 — 새 헤더를 추가한 사람이 제거 목록을 빠뜨리면 그 헤더는 위조 가능해진다.
- 🔴 **서비스를 header 모드로 바꾸기 전에, 게이트웨이를 거치지 않고 그 서비스를 사용자 신원으로 부르는 호출자를 찾을 것**
  (다른 언어 포함). recommendation(Python)→skin 이 `Authorization` 만 들고 불러 전부 401 이 될 뻔했다 — **Java 테스트로는 안 잡힌다.**
- ⚠️ 만료 테스트 토큰을 `iat=지금`, `exp=과거`로 만들면 `expiresAt must be after issuedAt`(형식 오류)로 거부되어
  **엉뚱한 이유로 통과**한다. `iat` 을 `exp` 보다 앞에 둘 것. 보안 테스트는 **"한 가지만 틀린" 토큰**으로 만든다.
- 🔴 **공유 키 비교에서 "서버 키가 비어 있음"을 먼저 거를 것** — `MessageDigest.isEqual(빈 값, 빈 값)` 은 **true** 다.
  키 설정을 빠뜨린 서버에 빈 헤더를 보내면 통과한다. ✅ 서버 키가 비면 무엇이 와도 거부(fail-closed, `ServiceKeyFilter`).
- ⚠️ 내부 API 키 검사를 **컨트롤러마다 복사하지 말 것** — 한 줄을 빠뜨린 문이 조용히 열린다(identity `/internal/**` 가 그렇게
  열려 있었다). 경로(`/internal/**`)로 거는 필터 하나로. 단 `@Component` 로 두면 공통 모듈을 스캔하는 모든 서비스에 걸리니 쓰는 쪽이 직접 끼운다.
- ✅ 보안 필터·위조 테스트는 **이빨을 확인**한다 — 필터 등록 줄을 일부러 빼고 돌려 위조 테스트가 실패하는지 본다(#36).

## 40. 외부 푸시(FCM)·HTTP 오류 본문으로 분류할 때 (2026-09-15 실측)

- 🔴 **`SimpleClientHttpRequestFactory`(`HttpURLConnection`)는 본문을 실은 요청이 401 을 받으면 응답 본문을 버린다**(404 는 멀쩡하다).
  오류를 **본문으로** 가르는 어댑터(#17)가 401 에서만 조용히 오판한다 — FCM 의 `THIRD_PARTY_AUTH_ERROR` 를 "우리 토큰 만료"로 읽고 재시도해 `DELIVERED` 가 됐다.
  ✅ 그런 어댑터는 `JdkClientHttpRequestFactory`. ✅ 계약 테스트는 운영과 **같은 조립 메서드**로 만든다(테스트가 클라이언트를 따로 고르면 못 잡는다).
- 🔴 **FCM 기기 해제(`TOKEN_INVALID`)는 `details[].errorCode` 가 `UNREGISTERED`·`SENDER_ID_MISMATCH` 일 때만.** 상태코드로 판정하지 말 것 —
  `INVALID_ARGUMENT` 는 토큰/페이로드를 구분하지 않고(페이로드 버그 한 번에 전 기기 해제), errorCode 없는 404 는 `project_id` 오류다.
- ⚠️ `ApplicationContextRunner` 에는 `ApplicationConversionService` 가 없다 — `@Value Duration "3s"` 가 변환 실패로 죽어
  **"기동 실패" 단언이 엉뚱한 이유로 통과한다.** 실패 메시지까지 단언할 것.
- 🔴 **자격증명 파일은 `.gitignore` 와 `.dockerignore` 둘 다에.** Dockerfile 1단계가 `COPY . .` 라(#37) 후자가 빠지면 모든 이미지 빌드에 실려 간다.
- ⚠️ **firebase-admin 을 들이지 말 것** — Jackson 2 + grpc·netty·firestore 등 99 jar(bootJar 69→129MB). 결정·수치는 research R9 갱신.
- 근거/상세: `.dev/learnings/httpurlconnection-401-body-and-fcm.md`.

## 41. 네이티브 쿼리 리스트 파라미터·`@RequestParam List` 쉼표 분할 (2026-09-21)
- 🔴 네이티브 쿼리에서 `List` 파라미터는 `(?, ?)` 로 펼쳐진다 → `array[:list]` 가 **행(record)** 이 되어
  `a column definition list is required for functions returning "record"`. `in (:list)` 밖에서는 `String[]` + `cast(:x as text[])`.
- 🔴 `@RequestParam List<String>` 은 **값이 하나면 쉼표로 쪼갠다** — 쉼표가 든 값(INCI `1,2-HEXANEDIOL`)을 받으면 `MultiValueMap` 으로 읽을 것.
- ⚠️ 사용자 입력 부분 일치는 `like` 대신 `strpos` — `%`·`_` 가 와일드카드가 되지 않는다.
- 근거/상세: `.dev/learnings/native-query-list-params-and-comma-split.md`.

## 42. Kafka 소비자 — 계약 이벤트를 받을 때 (2026-10-15 실측)
- 🔴 공통 기본값(`JacksonJsonDeserializer` + `use.type.headers=true`)으로는 **타입 헤더 없는 계약 이벤트를 못 읽는다** —
  `@KafkaListener(containerFactory = ContractEventListenerAutoConfiguration.CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY)`(값=String)로 받는다.
  서비스 `application.properties` 에서 deserializer 를 바꾸면 **import 한 yml 이 이겨 조용히 무시된다.**
- 🔴 `DefaultErrorHandler` 는 기본적으로 `ClassCastException`·변환 예외 등을 "재시도 불가"로 보고 **로그만 남기고 건너뛴다** —
  백오프를 무제한으로 줘도 그 예외는 한 번에 버려진다. 건너뛰면 안 되는 이벤트(탈퇴)는 `setClassifications(Map.of(), true)`.
  (`UserDeletedEventRetryTest` — 그 줄을 빼면 실패하는 것 확인)
- ⚠️ 리스너 팩토리 빈이 둘이 되면 `getBean(ConcurrentKafkaListenerContainerFactory.class)` 가 깨진다 — 이름으로 꺼낼 것.
- ⚠️ Boot 의 Kafka 빈(ConsumerFactory·설정기)을 쓰는 자동 설정은 `afterName = KafkaAutoConfiguration` + `@ConditionalOnBean` 으로 —
  공통 `SeoulectionKafkaAutoConfiguration` 은 `before` 라 거기 두면 Kafka 자동 설정 없는 컨텍스트에서 죽는다.
- ⚠️ 공통 yml 의 `missing-topics-fatal=true` 는 계약 이벤트 팩토리에서만 끈다 — 켜 두면 토픽이 없거나 Kafka 가 잠깐 죽은 사이
  재시작한 서비스가 **통째로 안 뜬다**(부가 기능 때문에 피부 분석이 멈춘다, 2026-10-15 리뷰). 대가: 토픽 이름이 틀려도 기동은 된다(소비 0).
  테스트는 리스너 기동 전에 토픽을 만드는 빈을 둔다 — 나중에 생긴 토픽은 메타데이터 갱신 때에야 잡혀 테스트가 흔들린다.
