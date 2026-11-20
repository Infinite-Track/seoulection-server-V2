# Testcontainers 2.0 (Boot 4.1) 함정 모음

Boot 4.1.0의 BOM은 **Testcontainers 2.0.5**(메이저 2.x)를 관리한다. 1.x와 아티팩트명·패키지·제네릭이 달라
1.x 기억으로 쓰면 전부 깨진다. 2026-06-28 Mongo 원본 저장 통합 테스트 붙이며 확인.

## 1. 아티팩트명에 `testcontainers-` 접두사
- ❌ `org.testcontainers:junit-jupiter` / `:mongodb` / `:postgresql` → 버전 해석 실패(`Could not find ...:.`).
- ✅ `org.testcontainers:testcontainers-junit-jupiter` / `:testcontainers-mongodb` / `:testcontainers-postgresql`.
- 근거: `spring-boot-dependencies-4.1.0.pom` → `<testcontainers.version>2.0.5` + `testcontainers-bom` import.
  그 BOM의 artifactId가 `testcontainers-mongodb` 등으로 바뀜(2026-06-28 확인).

## 2. 컨테이너 클래스 패키지 이동 + 제네릭 제거
- ❌ `org.testcontainers.containers.PostgreSQLContainer` / `...MongoDBContainer` → **deprecated**(컴파일은 되나 경고).
- ✅ `org.testcontainers.postgresql.PostgreSQLContainer` / `org.testcontainers.mongodb.MongoDBContainer`.
- ✅ 새 `PostgreSQLContainer`는 **제네릭이 아님**(self-type 제거). `PostgreSQLContainer<?>` → `PostgreSQLContainer`.
  (구 1.x는 `PostgreSQLContainer<SELF>` 형태라 `<>` 필요했음 → 그대로 쓰면 "type does not take parameters".)

## 3. `@DataMongoTest`는 기본 클래스패스에 없다 (Boot 4 모듈화)
- `spring-boot-test-autoconfigure`에 `DataMongoTest.class` 없음. 슬라이스 쓰려면
  `org.springframework.boot:spring-boot-data-mongodb-test-autoconfigure` 별도 추가 필요.
- 회피책(채택): 리포지토리 통합 테스트를 `@SpringBootTest + @Import(TestcontainersConfiguration)`로 작성.
  `SeoulectionApplicationTests`와 **설정이 동일하면 Spring 컨텍스트 캐시를 공유** → 컨테이너 추가 기동 없음.

## 4. @ServiceConnection으로 application.properties를 덮어쓴다
- `TestcontainersConfiguration`에 `@Bean @ServiceConnection`으로 컨테이너를 등록하면,
  접속정보가 datasource/mongodb 설정에 자동 주입되어 `application.properties`의 localhost를 테스트 동안 대체.
- 덕분에 `ddl-auto=create`인 풀 컨텍스트 테스트도 로컬 DB 없이 격리된 컨테이너에서 통과.

## (부수) Homebrew mongodb tap 신뢰
- `brew install mongodb-community` 전에 `brew trust mongodb/brew` 필요(신버전 Homebrew가 서드파티 tap 거부).
  안 하면 install/`brew services start`가 "Refusing to load formula ... untrusted tap"으로 막힘.
