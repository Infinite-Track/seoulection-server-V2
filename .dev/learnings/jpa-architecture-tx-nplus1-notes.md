# 개념 정리: 계층/포트 · JPA 영속 · 트랜잭션 · N+1 (survey 코드 기준)

> **성격**: 디버깅 함정 기록이 아니라 **학습 정리**다. 2026-07-18 세션에서 `survey` 도메인 코드를 놓고
> "왜 이렇게 짰나"를 파고든 내용을 나중에 다시 보려고 남긴다. 근거 코드 경로를 함께 적는다.
> (검증된 함정은 `likely-mistakes.md` / 다른 `learnings/*` 참조.)

---

## 1. EnumSet 정규화 — 경계에서 한 번 방어

`SurveyResponse.of(...)`(`survey/domain/entity/SurveyResponse.java`)가 입력 컬렉션을 `EnumSet`으로 정규화한다.

```java
EnumSet<AvoidanceFlag> normalized = avoidances.isEmpty()
        ? EnumSet.noneOf(AvoidanceFlag.class)   // 빈 경우: 타입 명시로 빈 집합
        : EnumSet.copyOf(avoidances);           // 원소 있으면 복사
```

- **빈 값이 들어가면?** `null`이 아니라 **원소 0개의 빈 `EnumSet`**. `isEmpty()==true`인 정상 컬렉션.
- **왜 삼항인가?** `EnumSet.copyOf(Collection)`은 인자가 `EnumSet`이 아니고 **비어 있으면** 첫 원소로 타입을
  못 정해 `IllegalArgumentException`을 던진다. 그래서 빈 경우만 `noneOf`로 분기.
- EnumSet은 **중복 제거 + enum 선언 순서 정렬**(결정성)을 준다. 이걸 `Collections.unmodifiableSet`으로 감싸
  불변 `Set`으로 노출(`Set.copyOf`는 순서 미보장이라 안 씀).

**왜 파라미터/필드를 EnumSet으로 안 두나:**
- 파라미터는 `Collection` — 호출자(Jackson이 만든 `ArrayList` 등)가 EnumSet을 못 만드니 넓게 받아 안에서 정규화.
- 필드는 `Set` — `EnumSet`은 가변(add/remove)이라 노출하면 불변성 누수. `unmodifiableSet` 래퍼 타입도 `Set`이지 EnumSet 아님.
- 즉 **EnumSet은 "정규화 도구"로 내부에서만**, 입구는 넓게(`Collection`)·출구는 안전하게(불변 `Set`).

---

## 2. DTO를 계층별로 나누는 이유 — 의존 방향(안쪽으로)

같은 `avoidances`가 흐름을 따라 타입을 갈아탄다:

```
SurveySubmitRequest (presentation.dto.request)   ← 웹 입구
   ↓ 컨트롤러가 번역 (+userId 주입)
SubmitSurveyCommand (application.dto.command)     ← 유스케이스 입력
   ↓ 서비스가 도메인으로
SurveyResponse (domain.entity)                    ← 순수 도메인
   ↓ 결과로
SurveyResult (application.dto.result)             ← 유스케이스 출력
```

- 내용이 거의 같아도 나누는 이유 = **의존 방향**. `presentation → application → domain`(안쪽으로만).
- request를 서비스에 그대로 넘기면 `application`이 `presentation`을 import → **역류**. 그래서 컨트롤러가
  `SurveyController.submit`에서 `request → command`로 번역한다.
- `SurveyResult` javadoc이 이걸 명시: "presentation 타입을 application이 import하면 의존이 바깥으로 역류".
- **enum 공유는 위반 아님**: request·command·result 모두 `domain.enums.AvoidanceFlag`를 참조 → 전부 **안쪽(domain)을 향한** 의존이라 OK.
  - 규칙: **바깥→안 = OK, 안→바깥 = 위반.** 방향만 맞으면 타입 공유 자유.

---

## 3. 도메인 간 결합은 포트로 — `common`엔 업무 DTO를 안 넣는다

`common`에 있는 건 DTO가 아니라 **횡단 관심사**: `ApiResponse<T>`(응답 봉투), `AuthenticatedUser`(인증 주체), 보안/예외 인프라.

- `ApiResponse<SurveyResult>` = **봉투(common)** 안에 **알맹이(도메인 DTO)**. 봉투가 공용이라고 알맹이까지 common으로 올리지 않는다.
- `AuthenticatedUser` javadoc: "인증은 skin·product가 모두 필요로 하는 횡단 관심사다. 이걸 `user` 도메인에 두면 `skin → user` 직접 결합이 생긴다."
- **기준: 한 도메인의 업무 개념 → 그 도메인. 모든 도메인이 밟는 인프라/계약 → common.**

**도메인 A가 B의 데이터를 필요로 하면?** B의 내부 DTO를 끌어다 쓰지 말고 **포트 인터페이스**:
1. 소비자(A)가 **자기 언어로** 포트를 정의(`A.application.port`). 반환 타입도 A 소유(부패방지).
2. A의 서비스는 포트만 의존.
3. 어댑터(`A.infrastructure.*`)가 **유일하게 두 도메인을 알고** B→A로 번역하며 포트 구현.
4. 결과: A의 core는 자기 포트만 봄, B는 A를 전혀 모름, 결합이 어댑터 한 파일에 갇힘.

- **포트 소유자는 반드시 소비자.** 제공자에 포트를 두면 방향이 뒤집힌다(DIP 위반).
- **언제?** 도메인 간 호출이 실제로 생길 때만(YAGNI). 현재 MVP엔 없어 도메인들이 서로 import 안 함.

---

## 4. 영속: 도메인 엔티티 ↔ JPA 엔티티 2겹 + 리포지토리 포트/어댑터

리포지토리도 3번과 같은 포트/어댑터다. 단지 상대가 "다른 도메인"이 아니라 "기술(JPA/Postgres)".

| 역할 | 파일 |
|------|------|
| 포트 (domain 소유) | `domain/repository/SurveyResponseRepository` |
| 어댑터 (infra) | `infrastructure/persistence/jpa/SurveyResponseRepositoryImpl` |
| Spring Data (내부, package-private) | `SurveyResponseJpaRepository extends JpaRepository<SurveyResponseJpaEntity, Long>` |
| 영속 엔티티 | `SurveyResponseJpaEntity` (`@Entity`, jsonb 매핑) |

**왜 도메인 엔티티에 `@Entity` 안 붙이고 2겹으로 나눠 변환하나:**
1. **도메인 순수성**: 붙이면 domain이 `jakarta.persistence`/hibernate를 import → 4계층 중심축 붕괴.
2. **요구사항 충돌**: 도메인은 `record`+불변+`Set`, JPA는 무인자 생성자(record 불가)+가변 필드+순서 있는 `List`(jsonb). 합치면 도메인이 진다.
3. **불변식 재검증 관문**: `toDomain()`이 `SurveyResponse.of(...)`를 다시 호출 → DB에서 읽은 값도 도메인 관문 통과. 합치면 Hibernate가 리플렉션으로 필드에 꽂아 **검증 우회**.
4. **영속 교체 자유**: jsonb→조인테이블/Mongo로 바뀌어도 JpaEntity+Impl만 수정, 도메인·포트 불변.

- **대가**: 클래스 2벌 + `fromDomain`/`toDomain` 보일러플레이트. 불변식·폴리글랏이 중요해 감수.
- **예외(교리 아님)**: `SkinAnalysisRaw.rawResponse`는 "스키마리스 JSON 통째"가 도메인 개념 자체라 `org.bson.Document`를 그대로 씀.
  기준: **영속 타입 ≠ 도메인 개념 → 쪼갠다. 영속 타입 = 도메인 개념 → 그대로.**

---

## 5. Spring Data가 프록시를 만드는 원리

`interface ...JpaRepository extends JpaRepository<T, ID>`만 선언하면 구현체가 자동 생성된다. (제네릭은 T=엔티티, ID=PK 타입 — "자기 자신"이 아님.)

**기동 시:**
1. `@EnableJpaRepositories`가 `Repository` 상속 인터페이스를 스캔 → 각각 `JpaRepositoryFactoryBean`(FactoryBean) 등록.
2. `JpaRepositoryFactory.getRepository()`가 **JDK 동적 프록시**(인터페이스 기반) 조립. 백킹 구현 = `SimpleJpaRepository`(EntityManager 보유), 인터셉터 체인 부착.
3. CRUD가 아닌 선언 메서드(`findByUserId` 등)는 `QueryLookupStrategy`로 **실행계획을 미리 파싱**(`PartTree`/`@Query`). → 잘못된 필드명이면 **기동 실패**(런타임 아님).

**호출 시** `QueryExecutorMethodInterceptor`가 3갈래 분기:
- 기본 CRUD(save/findById…) → `SimpleJpaRepository`
- 파생 쿼리 → 미리 만든 `RepositoryQuery`
- default 메서드 / 커스텀 fragment → 그쪽

**upsert의 정체**: `SimpleJpaRepository.save`는 `isNew(entity)`면 `persist`, 아니면 `merge`.
`SurveyResponseJpaEntity`는 `userId`가 **할당형 `@Id`**(`@GeneratedValue` 없음) → 항상 non-null → 항상 `merge` → "사용자당 1행 교체(upsert)".
그래서 javadoc이 "`Persistable` 구현해서 이 동작 바꾸지 말 것"이라 경고.

---

## 6. 트랜잭션 경계 & 전파(propagation)

**경계가 어디 걸리나** (survey엔 `@Transactional` 없음 — `like` 도메인만 씀):
- `SimpleJpaRepository`가 클래스 `@Transactional(readOnly=true)` + 쓰기 메서드에 `@Transactional` 오버라이드를 이미 갖고 있어, **`jpaRepository.save()` 호출 자체가 트랜잭션 경계**.
- `@Repository`(어댑터)는 트랜잭션 아님 — **예외 변환만**.
- 유스케이스가 쓰기를 여러 번 하면 각 호출이 **독립 트랜잭션**(원자성 없음) → 그때 **서비스에 `@Transactional`**을 붙여 경계를 올린다. **트랜잭션 경계는 서비스(유스케이스)에 두는 게 정석.**

**전파 7종** (두 축: 기존 트랜잭션 있으면 / 없으면):

| 옵션 | 있으면 | 없으면 |
|------|--------|--------|
| **REQUIRED**(기본) | 합류 | 새로 생성 |
| **REQUIRES_NEW** | 기존 보류 + 새로 생성 | 새로 생성 |
| **NESTED** | 기존 안에 세이브포인트 | 새로 생성 |
| SUPPORTS | 합류 | 트랜잭션 없이 |
| NOT_SUPPORTED | 기존 보류 + 트랜잭션 없이 | 트랜잭션 없이 |
| MANDATORY | 합류 | 예외 |
| NEVER | 예외 | 트랜잭션 없이 |

**REQUIRES_NEW vs NESTED — 핵심 차이(자주 헷갈림):**
- **REQUIRES_NEW** = 물리적으로 **별개 트랜잭션**. 안쪽이 커밋하면, **바깥이 롤백돼도 안쪽은 살아남음**. (감사 로그/이력용)
- **NESTED** = 같은 물리 트랜잭션 안의 **세이브포인트**. **바깥이 롤백되면 안쪽도 같이 롤백**됨.

| | 안쪽 실패 → 바깥 | 바깥 실패 → 안쪽 |
|---|---|---|
| REQUIRES_NEW | 바깥 삶 | **안쪽 삶(커밋 유지)** |
| NESTED | 바깥 삶(세이브포인트로만 롤백) | **안쪽도 롤백** |

- "메인 실패해도 반영 유지"를 원하면 **REQUIRES_NEW만** 된다.
- **NESTED 세이브포인트의 진짜 용도**: 바깥 실패 방어가 아니라, **안쪽 실패를 잡아(try/catch) 그 부분만 롤백하고 나머지는 계속**.
  예) 100건 배치에서 실패분만 건너뛰고 나머지 커밋. 세이브포인트는 **롤백 목표지점**이지 재실행 지점이 아니다(자동 재실행 X).
- **셀프 인보케이션 함정**: 같은 빈 안에서 `this.inner()`로 부르면 **프록시를 우회해 `@Transactional` 무시**됨. 전파가 안 먹는 대표 원인.

---

## 7. `toDomain()`이 트랜잭션 밖에서 도는 문제 (현재는 안전)

`SurveyResponseRepositoryImpl.save`:
```java
return jpaRepository.save(...fromDomain(response)).toDomain();
//     └ 여기서 tx 열고 리턴하며 커밋·Session 닫힘 ┘
//                                       └ toDomain()은 tx 밖에서 실행
```

- 지연 로딩 필드는 **처음 접근할 때** SQL을 날리는데, 그건 **열린 Hibernate Session**(=트랜잭션에 묶임)이 필요.
- tx 닫힌 뒤 지연 필드 접근 → `LazyInitializationException: no Session`.
- **survey는 안전한 이유**: `avoidances`/`concerns`가 `@JdbcTypeCode(SqlTypes.JSON)` **jsonb 기본 속성**(연관 아님)이라 엔티티 로딩 시 이미 다 채워짐 → 추가 SQL 불필요.
- **⚠️ 나중에 `@OneToMany` 같은 지연 연관을 추가하면** 이 `toDomain()`이 갑자기 터진다. 그때 해법: 서비스에 `@Transactional`로 경계 확장 / fetch join / EAGER.

---

## 8. N+1과 해결 3종 + 페이징

**N+1**: 부모 N건 조회(1) + 각 부모의 지연 연관 접근마다 쿼리(N) = 1+N번.

| 도구 | SQL | 페이징(컬렉션) | 용도 |
|------|-----|----------------|------|
| 지연 로딩만 | 1+N ❌ | 정상 | (문제 상황) |
| **JOIN FETCH** | 1 | **깨짐** ❌ | 특정 조회에서 연관 확실히 쓸 때 |
| **@EntityGraph** | 1 | **깨짐** ❌ | JPQL 없이 애너테이션으로, 파생쿼리에 얹기/재사용(Named) |
| **@BatchSize / default_batch_fetch_size** | 1+⌈N/batch⌉ | **정상** ✅ | 컬렉션+페이징, 전역 안전망 |

**페이징이란**: `LIMIT`(페이지 크기)/`OFFSET`(건너뛰기)으로 DB가 **필요한 만큼만 잘라주는 것**.

**왜 컬렉션 fetch join이 페이징을 깨나**:
- 컬렉션 조인은 **부모 1건 → 여러 행**(뻥튀기). "부모 3건"이 결과로 6행 등.
- SQL `LIMIT 3`은 "행 3개"지 "부모 3건"이 아님 → 부모 중간에서 잘려 **결과가 틀림**.
- 그래서 Hibernate가 `LIMIT`을 SQL에 안 붙이고 **매칭 데이터 전부를 메모리로 올린 뒤 JVM에서 페이징** (`HHH000104` 경고). 데이터 많으면 **OOM**.
- **단서**: to-one(`@ManyToOne`) fetch join은 뻥튀기 없어 페이징 정상. **to-many + 페이징만** 문제.

**@EntityGraph 예:**
```java
@EntityGraph(attributePaths = {"항목들"})           // 즉석 지정
List<주문> findBy회원Id(Long id);

@EntityGraph(attributePaths = {"항목들.상품"})       // 중첩(점 표기)
Optional<주문> findById(Long id);
// Named: 엔티티에 @NamedEntityGraph(name="주문.상세",...) → @EntityGraph("주문.상세")
// type=FETCH(기본): 안 적은 필드 강제 LAZY / type=LOAD: 매핑대로
```

**@BatchSize 예 (페이징에서 빛남):**
```properties
# 전역 안전망 (application.properties) — 권장
spring.jpa.properties.hibernate.default_batch_fetch_size=100
```
```java
@OneToMany(mappedBy="주문", fetch=LAZY) @BatchSize(size=100) List<주문항목> 항목들; // 컬렉션
@Entity @BatchSize(size=100) class 회원 { ... }                                    // to-one은 대상 엔티티에
```
- 부모: 조인 없음 → `LIMIT`이 DB에서 정상 작동(페이징 정확).
- 자식: `WHERE 주문id IN (그 페이지의 id들)`로 **따로** 떠옴 → 뻥튀기 없음, N번을 ⌈N/batch⌉번으로.

**역할 분담(경쟁 아님):** batch = 전역 안전망 / fetch join·EntityGraph = 특정 조회 저격 / 컬렉션+페이징이면 fetch join 빼고 batch.

> 현재 survey는 연관관계 없이 jsonb 컬럼뿐이라 N+1 여지가 없다. 연관 있는 도메인(product 등)이 생기면 그때
> **전역 batch size 한 줄부터 깔고**, 화면별로 fetch join/EntityGraph를 얹는다.
