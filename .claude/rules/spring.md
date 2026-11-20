# Spring Boot 작성 규칙 (이 프로젝트: Boot 4.1.x)

## 🔴 먼저 확인: 서비스마다 구조가 다르다 (2026-09-17~)
- **헥사고날**: `gateway` · `identity-service` · `notification-service` — 아래 "헥사고날" 절을 따른다.
- **4계층**: `skin-service` · `product-service` · `api-server` — 그 아래 "4계층" 절을 따른다.
- 파일을 만들기 전에 **그 서비스의 기존 패키지를 열어 어느 쪽인지 확인할 것.** 한 서비스 안에서 두 구조를 섞지 않는다.

## 패키지 아키텍처 — 헥사고날 + 유스케이스 (gateway · identity · notification)

  | 패키지 | 무엇 | 예 |
  |------|------|----|
  | `domain.model` / `domain.exception` | 순수 모델·정책(기술 무의존) | `Notification`, `UserAccount`, `ConsentPolicy` |
  | `application.port.in` | **유스케이스 인터페이스 — 하나당 한 동작.** 입구(컨트롤러·스케줄러)는 이것만 본다 | `LoginUseCase`, `RegisterDeviceUseCase` |
  | `application.port.out` | 저장소·외부 호출 포트(구 `domain.repository` + application 포트) | `DeviceRegistrationRepository`, `PushSender`, `UserAccountPort` |
  | `application.service` | 유스케이스 구현. 여러 port.in 을 한 클래스가 구현해도 된다 | `AuthService`, `NotificationService` |
  | `application.dto` | command·result | `SignUpCommand`, `UserProfileResult` |
  | `adapter.in.web` / `adapter.in.scheduler` / `adapter.in.filter` | 입구 + 요청/응답 DTO(`dto/request`·`dto/response`) | `AuthController`, `NewProductScanScheduler` |
  | `adapter.out.persistence.*` / `adapter.out.client` / `adapter.out.<외부>` | port.out 구현 | `NotificationRepositoryImpl`, `FcmPushSender`, `UserAccountAdapter` |
  | `config` | 조립(보안·감사·예외 advice) | `NotificationSecurityConfig` |

- **의존 방향:** `adapter → application → domain`. domain 은 아무것도 import 하지 않는다. application 은 adapter 를 import 하지 않는다.
  **입구 어댑터는 `application.service` 의 구현 클래스를 import 하지 않는다** — port.in 만.
- **읽기/쓰기(CQRS, DB 공유):** 운영자가 직접 하는 쓰기만 `*-admin` 라이브러리 모듈로 뗀다(방향 `admin → core` 한쪽).
  사용자 본인의 쓰기(가입·기기 등록·읽음·동의)는 core 에 남는다. admin 입구는 `/internal/v1/admin/**` + `ServiceKeyFilter`.
  admin 모듈은 **기능이 생길 때** 만든다(빈 모듈 금지). 예외 매핑은 admin 이 아니라 조립 지점 advice 에 둔다(#34).
- **모듈 간 순환은 포트로 뒤집는다:** 조립 모듈(core)이 라이브러리(auth)를 포함하는데 라이브러리가 core 의 데이터를 써야 하면,
  라이브러리가 port.out 과 자기 모델을 **정의**하고 core 가 **구현**한다(예: `UserAccountPort` ← `UserAccountAdapter`).
- gateway 는 도메인이 없다 — 포트를 억지로 만들지 않고 `config` / `adapter.in.filter` / `adapter.in.web` 만 쓴다.

## 패키지 아키텍처 — 도메인 중심 + 4계층 (skin · product · api-server)
- **도메인 중심 패키지.** 모듈·배포 단위를 늘리는 것은 금지가 아니라 **근거를 요구한다** — 무엇이 그것을 요구하는지 명세/계획에 적는다(Constitution 원칙 II, v2.0.0). 근거 없이 "나중에 필요할 테니"로 나누지 말 것.
- 최상위는 도메인: `com.seoulection.skin`, `...user`, `...recommendation`, `...youtuber`.
- 도메인 내부는 **4계층**으로 나눈다 (2026-07-01 전환, 참조: `first-logistics.order` 구조):

  | 계층 | 무엇 | 예 |
  |------|------|----|
  | `presentation` | 웹 입구. 컨트롤러 + 요청/응답 DTO(`dto/request`, `dto/response`). | `SkinAnalysisController`, `AuthController`, `UserResponse` |
  | `application` | 유스케이스 orchestration. 서비스 + 유스케이스 DTO(`dto/command`·`query`·`result`) + 도메인이 부르는 포트 인터페이스. | `SkinAnalysisService`, `SkinAnalyzer`(port), `SkinCategoryReport`(result), `SignUpCommand` |
  | `domain` | 순수 도메인(기술 무의존). `entity`(순수) / `vo` / `enums` / `repository`(포트 인터페이스) / `exception`. | `SkinReport`, `CategoryScore`, `SkinCategory`, `SkinReportRepository`(interface), `SkinAnalysisException` |
  | `infrastructure` | 포트의 구현(어댑터). `persistence/jpa`·`persistence/mongo`(영속 엔티티+Spring Data+`*RepositoryImpl`), `analyzer`(외부 분석기 구현). | `SkinReportJpaEntity`, `SkinReportRepositoryImpl`, `MockSkinAnalyzer`, `AiLabToolsSkinAnalyzer` |

- **엔티티는 2겹:** `domain.entity`의 순수 엔티티(record, 애너테이션 0)와 `infrastructure.persistence`의
  영속 엔티티(`*JpaEntity`/`*Document`)를 **분리**한다. 도메인↔영속 변환(`toDomain`/`fromDomain`)은 영속 엔티티가 들고,
  `*RepositoryImpl`(어댑터)이 경계에서 호출한다. **도메인은 JPA/Mongo를 import하지 않는다.**
  (예외: 원본 무손실 보관의 `SkinAnalysisRaw.rawResponse`는 "스키마리스 JSON 통째"라는 도메인 개념 자체라 `org.bson.Document`를 그대로 쓴다.)
- **저장소 포트:** 인터페이스는 `domain.repository`, 구현은 `infrastructure.persistence`. Spring Data 인터페이스
  (`*JpaRepository`/`*MongoRepository`)는 infra 내부용(package-private)이고, 도메인·application은 포트만 본다.
- **의존 방향(안쪽으로):** `presentation → application → domain`, `infrastructure → (application·domain)`.
  domain은 아무 계층도 import하지 않는 중심. `vo`/`enums`는 domain 안에서도 최심부(아무것도 import 안 함).
  **application이 presentation DTO를 import하면 역방향 위반** → 컨트롤러가 request↔command, result↔response로 번역한다.
- 도메인 공통은 `com.seoulection.common` (`ApiResponse`, `GlobalExceptionHandler`, 인증 등 횡단 관심사).
- **금지:** `controller`, `service`를 최상위 패키지로 두는 기술-계층 우선 구조.
- 포트/어댑터를 아직 안 만든 도메인이라도 이 4계층 폴더 구획은 지킨다. 도메인이 커지면 통째로 모듈로 승격.

## 컨트롤러(presentation) = 입구
- 검증 + 입력 변환만. 도메인 로직은 application 서비스로 위임.
- **웹 request DTO → application command로 번역해 넘긴다** (application이 웹 타입을 모르게). 응답은 application `result`를 presentation `response`로 매핑. (skin `analyze`는 입력이 `byte[]`+userId뿐이라 command 없이 primitives로 넘기고, `SkinCategoryReport`(result)를 그대로 반환한다.)
- 분석 입력은 `byte[]`로 추상화돼 있다. 지금은 `MultipartFile`을 직접 받지만,
  **추후 "프론트 업로드 URL 수신"으로 바뀌어도 컨트롤러 입력부만 교체**하면 되고
  `SkinAnalyzer`/도메인은 불변. 이 경계를 깨지 말 것.
- URL prefix는 버전 포함: `/api/v1/<domain>/...`.
- **형식/웹 검증(`MultipartFile` 비었나·image/*인가·바이트 읽기)은 컨트롤러에 둔다.** 도메인 검증("얼굴 있나·분석 가능 품질인가")만 서비스로. `MultipartFile` 등 웹 타입을 도메인으로 끌고 들어가지 말 것 — 컨트롤러의 private 메서드(`validateImage`/`readBytes`)는 웹→`byte[]` 번역이라 컨트롤러가 맞다.

## 외부 의존 = 포트 뒤로 (application이 포트 정의, infrastructure가 구현)
- 외부 API/분석기는 `application`의 인터페이스(포트)로 정의하고 구현체(어댑터)를 `infrastructure`에 둔다.
  현재: `SkinAnalyzer`(application, interface) ← `MockSkinAnalyzer`/`AiLabToolsSkinAnalyzer`(infrastructure.analyzer).
- 실제 API 붙일 땐 새 구현체를 infra에 만들고 빈만 교체 (포트/호출부 불변).

## 응답 · 예외
- **모든 응답은 `ApiResponse<T>`로 감싼다** (`success`/`data`/`error`).
- 예외는 컨트롤러에서 잡지 말고 `@RestControllerAdvice`(`GlobalExceptionHandler`)에 핸들러 추가.
  - 입력 오류 → 400 `INVALID_INPUT`
  - 파트 누락(`MissingServletRequestPartException`) → 400
  - 용량 초과(`MaxUploadSizeExceededException`) → 413 `FILE_TOO_LARGE`
  - 그 외 → 500 `INTERNAL_ERROR` (사용자에겐 내부 상세 노출 금지)

## ⚠️ Spring Boot 4 버전 함정 (3.x와 다름 — 기억으로 쓰지 말 것)
- 웹 스타터: `spring-boot-starter-webmvc` (구 `-web`).
- 테스트 슬라이스 import: `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`
  (구 `org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest`).
- 자세한 경위: `.dev/learnings/springboot4-package-relocation.md`.

## 설정
- 업로드 한도 등은 `application.properties`에 명시 (현재 max-file-size=5MB).
