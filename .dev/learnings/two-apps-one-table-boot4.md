# 두 앱이 한 Postgres 테이블을 공유할 때 (api-server ↔ seoulection-admin)

2026-07-21, 설문 선택지 마스터를 어드민에서 CRUD하게 만들면서 겪은 것들.

## 1. Mongo 전용 앱에 JPA를 추가하면 기존 `@SpringBootTest`가 전부 죽는다

`seoulection-admin`은 Mongo만 쓰던 앱이라 `@SpringBootTest` 테스트들이 각자
`@Container static MongoDBContainer`만 띄우고 있었다. `spring-boot-starter-data-jpa`를 넣는 순간
컨텍스트가 DataSource를 요구해서 **기존 테스트 3개가 통째로 컨텍스트 로딩 실패**한다.
증상이 "내가 만진 적 없는 테스트가 깨짐"으로 나타나 원인을 엉뚱한 데서 찾기 쉽다.

✅ 컨테이너 선언을 클래스마다 두지 말고 공용 `TestcontainersConfiguration`(`@TestConfiguration`)에
모아 `@Import`한다. 새 테스트가 하나를 빠뜨리는 실수가 구조적으로 불가능해지고, 컨텍스트 캐시도 공유된다.

## 2. 스키마 주인을 반드시 하나로 정한다 — 양쪽 `ddl-auto=update`는 금지

`ddl-auto=update`인 앱이 둘이면 같은 테이블 DDL을 서로 밀어낸다.
✅ 도메인 소유자(api-server)만 `update`, 소비자(admin)는 **`none`**.
⚠️ 대신 소비자 쪽은 매핑이 어긋나도 **기동 때 안 터지고 쿼리 시점에** 터진다. 컬럼을 바꾸면
반대편 엔티티도 같이 고쳐야 하며, **이 어긋남을 잡아주는 테스트는 존재하지 않는다**
(어드민 테스트는 어드민 매핑으로 스키마를 만들기 때문에 항상 자기 자신과는 일치한다).

## 3. `@Enumerated(STRING)` + `ddl-auto=update` → **CHECK 제약이 자동 생성된다**

Hibernate 6.6+/Boot 4는 문자열 enum 컬럼에 값 목록 CHECK를 만든다. 실측:

```
"survey_option_question_key_check" CHECK (question_key::text = ANY (ARRAY['AVOIDANCE','CONCERN']))
```

→ 소비자 앱(admin)이 자기 enum에만 상수를 추가하고 insert하면 **DB가 거부**한다.
enum 상수는 양쪽 저장소에서 동시에 늘려야 하고, 실제 반영은 스키마 주인이 재기동해 제약을 갱신해야 한다.

## 4. 시드는 `postgres-init/`으로 충분하지 않다

`docker-entrypoint-initdb.d`는 **볼륨이 비어 있을 때 한 번만** 실행된다. 이미 데이터가 있는 로컬 DB와
Testcontainers(매번 새 컨테이너지만 init 마운트가 없음)를 둘 다 못 덮는다.
✅ Flyway가 없는 이 저장소에선 `ApplicationRunner` + `ON CONFLICT DO NOTHING`이 세 경우를 모두 덮는 유일한 방법.
⚠️ 시드가 **덮어쓰기(upsert)면 안 된다.** 관리자가 고친 값을 재기동마다 되돌려 CRUD를 무의미하게 만든다.

## 5. Java 17 프로젝트에서 `List.getFirst()`

`getFirst()`/`getLast()`는 **Java 21**(SequencedCollection)이다. 두 저장소 모두 toolchain 17이라 컴파일 실패.
IDE·습관으로 쉽게 섞여 들어온다. `get(0)`을 쓴다.
