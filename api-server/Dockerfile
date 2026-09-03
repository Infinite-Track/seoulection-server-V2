FROM eclipse-temurin:17-jdk AS builder

WORKDIR /workspace

# ⚠️ 빌드 컨텍스트는 api-server/ 가 아니라 **저장소 루트**다(2026-09-01 변경).
#    Gradle 빌드 루트가 루트로 올라가면서 gradlew·settings.gradle.kts 가 여기 없어졌고,
#    api-server 는 platform/* 를 project(":...") 로 참조하므로 그 소스도 컨텍스트 안에 있어야 한다.
#    → compose·CI 의 context 를 "." 로, dockerfile 을 "api-server/Dockerfile" 로 지정한다.

# 1) 래퍼와 "빌드 스크립트만" 먼저 복사한다.
#    Docker는 어떤 레이어가 바뀌면 그 아래를 전부 다시 실행하므로, 소스보다 위에 둬야
#    아래 의존성 레이어가 살아남는다.
COPY gradlew .
COPY gradle ./gradle
COPY settings.gradle.kts build.gradle.kts ./
# 🔴 settings.gradle.kts 에 등재된 프로젝트는 api-server 가 의존하지 않더라도 **디렉터리가 존재해야** 한다.
#    없으면 설정 단계에서 죽는다: "Configuring project ':x' without an existing directory is not allowed."
#    ⚠️ 모듈 목록을 여기서 손으로 유지하지 말 것 — 2026-09-01 에 두 번 연속 빠뜨렸다
#       (platform/persistence, services/*). 통째로 복사하는 편이 안전하다.
#       platform·services 는 작고 자주 안 바뀌므로 아래 의존성 캐시도 대체로 살아남는다.
COPY platform ./platform
COPY services ./services
COPY api-server/build.gradle.kts ./api-server/
RUN chmod +x ./gradlew

# 2) 의존성을 이 레이어에 구워둔다. 위 빌드 파일들이 안 바뀌면 통째로 CACHED가 된다.
#    ⚠️ 캐시 마운트(--mount=type=cache)로 바꾸지 말 것 — 마운트 내용물은 레이어에 남지 않고
#       BuildKit의 캐시 exporter도 그것만은 내보내지 않아, GitHub Actions처럼 매번 새 러너인
#       환경에서는 효과가 0이 된다. 레이어에 굽는 방식만 로컬·CI 양쪽에서 통한다.
RUN ./gradlew :api-server:resolveDependencies --no-daemon

# 3) 소스는 마지막. 여기가 바뀌어도 2)는 재사용되므로 컴파일만 다시 한다.
COPY api-server/src ./api-server/src
RUN ./gradlew :api-server:bootJar --no-daemon

FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=builder /workspace/api-server/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
