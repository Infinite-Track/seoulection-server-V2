FROM eclipse-temurin:17-jdk AS builder

WORKDIR /workspace

# ⚠️ 빌드 컨텍스트는 이 디렉터리가 아니라 **저장소 루트**다.
#    Gradle 빌드 루트가 루트이고, identity 는 platform/* 를 project(":...") 로 참조하므로
#    그 소스도 컨텍스트 안에 있어야 한다(api-server/Dockerfile 과 같은 이유).
#    → compose 는 context: "." · dockerfile: "services/identity-service/Dockerfile".

# 1) 래퍼와 "빌드 스크립트만" 먼저. 소스보다 위에 둬야 아래 의존성 레이어가 살아남는다.
COPY gradlew .
COPY gradle ./gradle
COPY settings.gradle.kts build.gradle.kts ./
# 🔴 settings.gradle.kts 에 등재된 프로젝트는 의존하지 않더라도 **디렉터리가 존재해야** 한다.
#    없으면 설정 단계에서 죽는다("Configuring project ':x' without an existing directory is not allowed").
#    ⚠️ 모듈 목록을 손으로 유지하지 말 것 — 통째로 복사한다(likely-mistakes #30).
COPY platform ./platform
COPY services ./services
COPY api-server/build.gradle.kts ./api-server/
RUN chmod +x ./gradlew

# 2) 의존성을 이 레이어에 굽는다. 빌드 파일이 안 바뀌면 통째로 CACHED.
#    ⚠️ 캐시 마운트로 바꾸지 말 것 — 매번 새 러너인 CI 에서 효과가 0이 된다.
RUN ./gradlew :services:identity-service:identity-app:resolveDependencies --no-daemon

# 3) 소스는 마지막.
#    ⚠️ 위에서 services 를 통째로 복사했으므로 소스도 이미 들어와 있다. 그래도 이 레이어를 두는 이유는
#       bootJar 를 소스 변경 시에만 다시 돌리기 위함이다.
RUN ./gradlew :services:identity-service:identity-app:bootJar --no-daemon

FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=builder /workspace/services/identity-service/identity-app/build/libs/*.jar app.jar

EXPOSE 8083

ENTRYPOINT ["java", "-jar", "app.jar"]
