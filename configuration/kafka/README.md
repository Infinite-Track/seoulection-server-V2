# configuration:kafka

Spring Boot 4.1 / Java 25용 선택적 Kafka 공통 모듈. 버전은 루트 BOM을 따른다.
`KafkaTemplate`, Producer/ConsumerFactory, `@KafkaListener` 컨테이너는 Boot 자동 설정을 사용한다.
공통 모듈은 다른 서비스나 DB에 의존하지 않는다. 아직 기존 서비스에 의존성을 추가하지 않았다.

## 서비스에 적용

실행 서비스의 `build.gradle.kts`:

```kotlin
implementation(project(":configuration:kafka"))
```

서비스 `application.properties` (기존 import가 있으면 쉼표로 추가):

```properties
spring.config.import=classpath:seoulection-kafka.yml
spring.kafka.client-id=${spring.application.name}
# 소비 서비스에서만 필요. 같은 서비스를 복제한 인스턴스는 같은 group-id 사용.
spring.kafka.consumer.group-id=${KAFKA_CONSUMER_GROUP_ID}
```

실행 환경에 `KAFKA_BOOTSTRAP_SERVERS=localhost:9092`를 지정한다. 컨테이너에서는
컨테이너에서 접근 가능한 브로커 주소를 쓴다. 루트 .env는 Spring이 자동으로 읽지 않으므로
IDE 환경변수 또는 Compose의 environment/env_file로 실제 프로세스에 전달한다.
토픽은 먼저 생성해야 한다. 모듈만 추가해도 Boot의 Kafka 빈은 생성되지만,
공통 기본값과 오류 정책을 적용하려면 반드시 위 config import가 필요하다.
`seoulection.kafka.enabled=false`는 공통 오류 정책만 끄며 Kafka 전체를 끄지 않는다.

송신은 `KafkaTemplate<String, Object>`을 주입하여
`template.send(topic, aggregateId, eventDto)`로 보낸다. 반환 Future의 실패를 반드시 처리한다.
공통 기본값은 Jackson JSON Serializer/Deserializer와 타입 헤더를 사용하므로, 한 토픽에서 여러 DTO를
자동으로 역직렬화할 수 있다. Consumer 서비스는 `spring.json.type.mapping`으로 허용할 짧은 타입명과
DTO 클래스를 매핑하고, `spring.json.trusted.packages`에는 신뢰할 계약 패키지만 지정한다.

```yaml
spring.kafka.consumer.properties:
  "[spring.json.type.mapping]": >
    productCreated:com.seoulection.contract.product.ProductCreatedEvent,
    productUpdated:com.seoulection.contract.product.ProductUpdatedEvent
```

```java
@KafkaListener(topics = "${app.kafka.topics.product-events}")
public void onMessage(ProductEvent event) { /* 타입별 처리 */ }
```

계약 DTO는 서비스 간 공유되는 `common:contract` 또는 별도 계약 모듈에 둔다. 타입 헤더를 사용하면
Java 클래스 경로가 메시지 계약에 포함되므로, 다른 언어 소비자나 독립 배포가 필요하면 `String`/`JsonNode`
수신 후 `eventType`과 `schemaVersion`으로 직접 변환하는 방식을 선택한다.

## 기본값과 실패 처리

| 영역 | 기본값 | 의미 |
|---|---|---|
| Producer | String key + Jackson JSON value, acks=all, enable.idempotence=true | DTO를 JSON으로 전송, 브로커 재시도 중 중복 전송 억제 |
| Consumer | String key + Jackson JSON value, type headers, enable-auto-commit=false | 메시지 헤더 타입에 맞춰 DTO 변환, 처리 결과에 따라 커밋 |
| 신규 그룹 | auto-offset-reset=earliest | 유효한 커밋 오프셋이 없을 때 보관 중인 처음부터 읽음 |
| Listener | single, ack-mode=record, concurrency=1 | 레코드 처리 성공 후 커밋 |
| 토픽 | 자동 생성 비활성, missing-topics-fatal=true | 준비되지 않은 토픽은 시작 실패 |
| 오류 | CommonContainerStoppingErrorHandler | 실패 시 해당 컨테이너 정지, 임의 복구/폐기 없음 |

실패 원인을 해결한 뒤 컨테이너 또는 서비스를 재시작한다. 미커밋 레코드는 재전달될 수 있다.
컨테이너 정지만으로 프로세스가 종료되지는 않으므로 컨테이너 중단과 consumer lag 알림이 필요하다.
서비스에서 `CommonErrorHandler` 빈을 제공하면 공통 정책은 물러난다.
재시도와 DLT가 필요하면 서비스에서 `DefaultErrorHandler` + `DeadLetterPublishingRecoverer`를
구성하고 횟수/간격, DLT 발행 실패 처리, DLT 모니터링/재처리 정책을 함께 정한다.
DLT 송신 실패를 성공으로 취급하지 않도록 `setFailIfSendResultIsError(true)`를 검토한다.

Producer 멱등성은 DB 갱신/소비자 부수효과의 exactly-once를 보장하지 않는다.
이벤트 ID 기반 중복 처리 방지와 DB 변경+이벤트 발행의 원자성이 필요하면 outbox를 서비스에서 구현한다.
기본 설정은 비트랜잭션 단건 리스너용이다. batch/manual ack 또는 Kafka 트랜잭션으로 변경할 때는
오류 처리와 커밋 정책도 함께 변경한다.

설정 변경은 환경변수 또는 서비스의 profile 설정에서 `spring.kafka.*`로 덮어쓴다.
주의: import한 파일이 import를 선언한 동일 문서보다 우선하므로, 같은 키를 동일 문서에 넣지 말고
`application-prod.yml` 등의 프로필 문서 또는 환경변수로 재정의한다.

## 계약 이벤트 소비 — `contractEventKafkaListenerContainerFactory` (2026-10-15)

seoulection-event-contracts 의 이벤트(예: `identity.user.deleted.v1`)는 **타입 헤더 없는 순수 JSON** 이라 위 기본 팩토리
(JacksonJson + 타입 헤더)로는 읽을 수 없다. `ContractEventListenerAutoConfiguration` 이 별도 팩토리를 만든다.

```java
@KafkaListener(topics = "${...}", containerFactory = ContractEventListenerAutoConfiguration.CONTRACT_EVENT_LISTENER_CONTAINER_FACTORY)
public void on(String payload) { /* JSON 을 직접 해석하고 eventType·schemaVersion 확인 */ }
```

| 영역 | 기본 팩토리 | 계약 이벤트 팩토리 |
|---|---|---|
| value | JacksonJson + 타입 헤더 | **String** |
| 실패 | 컨테이너 정지 | **무제한 재시도**(1s→최대 60s), 어떤 예외도 건너뛰지 않음 |
| 토픽 없음 | 기동 실패 | **기동은 한다** — 리스너만 계속 시도(그동안 소비 0) |

- 🔴 `containerFactory` 를 빠뜨리면 기본 팩토리로 붙어 **메시지를 못 읽는다**(기동은 정상이라 눈치채기 어렵다).
- 🔴 `group-id` 는 서비스마다 달라야 한다 — 같으면 이벤트를 나눠 받아 서로의 몫을 놓친다.
- 깨진 메시지는 그 파티션을 멈춘다 → consumer lag 알림이 필요하다.

## 직접 결정/설정할 체크리스트

- [ ] **연결:** 환경별 `KAFKA_BOOTSTRAP_SERVERS`, 브로커 `advertised.listeners`, DNS/포트/방화벽.
- [ ] **적용 서비스:** Kafka가 필요한 실행 모듈에 의존성과 config import 추가.
- [ ] **소비 그룹:** `KAFKA_CONSUMER_GROUP_ID`. 독립적으로 전체 이벤트를 받아야 하는 서비스는 다른 그룹 사용.
- [ ] **토픽 계약:** 토픽명, 이벤트 스키마/버전/eventId, 순서 보장에 사용할 key(예: productId).
- [ ] **토픽 생성:** 파티션 수, replication.factor, min.insync.replicas, retention.ms/bytes, cleanup.policy.
      운영 출발점으로 브로커 3대 이상이면 replication.factor=3/min.insync.replicas=2를 검토.
      로컬 단일 브로커는 1/1. 실제 처리량과 장애 허용 수준에 맞춰 결정.
- [ ] **인증:** 운영 클러스터가 요구하는 `spring.kafka.security.protocol`, SASL mechanism/JAAS 또는 TLS 인증서.
      비밀값은 secret 저장소로 주입하며 저장소에 커밋하지 않는다. 토픽/consumer-group ACL도 부여.
- [ ] **처리량:** listener.concurrency, consumer.max-poll-records,
      consumer.properties[max.poll.interval.ms]. 처리 시간이 poll 간격을 넘지 않도록 조정.
      유효 병렬성은 그룹 내 총 소비자 수와 파티션 수에 제한됨.
- [ ] **재생 정책:** auto-offset-reset=earliest가 적절한지 확인. 기존 커밋 오프셋을 초기화하는 옵션은 아님.
- [ ] **실패 정책:** 기본 중단 방식 유지 또는 재시도 횟수/간격/DLT 토픽/재처리 담당자 확정.
- [ ] **중복/일관성:** 소비자 멱등 처리, 필요 시 outbox. 메일/푸시 등 부수효과 중복도 고려.
- [ ] **관측:** consumer lag, 전송 실패, 리스너 중단, DLT 증가 알림과 대시보드.
- [ ] **배포 확인:** 브로커 연결, 정상 송수신, 재시작 후 재수신, 실패 시 중단/복구 테스트.

SASL_SSL 클러스터 예시 (실제 인증 방식은 클러스터 제공자에 맞춘다):

```yaml
# application-prod.yml
spring:
  kafka:
    security:
      protocol: SASL_SSL
    properties:
      "[sasl.mechanism]": ${KAFKA_SASL_MECHANISM}
      "[sasl.jaas.config]": ${KAFKA_SASL_JAAS_CONFIG}
```

## 참고 문서

- [Spring Boot Kafka 설정/자동 구성](https://docs.spring.io/spring-boot/reference/messaging/kafka.html)
- [Spring Kafka 시작하기 — Boot starter](https://docs.spring.io/spring-kafka/reference/quick-tour.html)
- [Kafka Producer 설정 — acks, 멱등성, 전송 시간 제한](https://kafka.apache.org/40/configuration/producer-configs/)
- [Kafka Consumer 설정 — group, offset, poll](https://kafka.apache.org/40/configuration/consumer-configs/)
- [Spring Kafka 오류 처리 — 중단, 재시도, DLT](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html)

검증: `./gradlew :configuration:kafka:test :configuration:kafka:jar`.
실제 브로커 및 서비스별 이벤트 처리는 별도의 배포 환경 검증이 필요하다.
