# 어드민 이미지. 구조와 각 단계의 이유는 skin-app/Dockerfile·product-app/Dockerfile 주석과 같다(likely-mistakes #37).
# ⚠️ 빌드 컨텍스트는 **저장소 루트**다 — compose·CI 의 context 를 "." 로, dockerfile 을 "admin-app/Dockerfile" 로 준다.

# 1단계: Gradle 이 설정 단계에 읽는 파일만 남긴다(의존성 캐시가 남의 소스 변경에 깨지지 않게).
FROM eclipse-temurin:25-jdk AS buildfiles
WORKDIR /src
COPY . .
RUN find . -type d -name src -prune -exec rm -rf {} + \
 && find . -type f ! -name 'gradlew' ! -name 'gradlew.bat' \
           ! -name '*.gradle.kts' ! -name 'gradle.properties' ! -path './gradle/*' -delete

# 2단계: 의존성을 레이어에 굽는다.
# ⚠️ 모듈 경로(:admin-app:)를 빼고 부르지 말 것 — 전 서브프로젝트의 의존성을 다 받는다.
FROM eclipse-temurin:25-jdk AS builder
WORKDIR /workspace
COPY --from=buildfiles /src .
RUN chmod +x ./gradlew
RUN ./gradlew :admin-app:resolveDependencies --no-daemon

# 3단계: 소스는 자기 것만, 마지막에. 어드민은 common·configuration 에 의존하지 않는다(build.gradle.kts).
# ⚠️ 공통 모듈에 의존하게 바꾸면 여기에 COPY 를 같이 추가할 것 — 빠뜨리면 로컬·CI 는 통과하고 이미지 빌드에서만 죽는다.
COPY admin-app/src ./admin-app/src

# 🔴 build/assemble 금지 — *-plain.jar 가 하나 더 생겨 아래 COPY 글로브가 실패한다.
RUN ./gradlew :admin-app:bootJar --no-daemon

FROM eclipse-temurin:25-jre
WORKDIR /app

# 🔴 다른 Java 이미지와 같은 OTel 에이전트. 차트가 observability.enabled 면 JAVA_TOOL_OPTIONS 에 -javaagent 로 이 경로를 붙인다 —
#    jar 가 없으면 JVM 이 안 뜬다(2026-10-20 장애). 지금 admin-server 는 그 값을 켜지 않았지만, 켤 때 이미지를 다시 볼 필요가 없게 둔다.
ARG OTEL_JAVA_AGENT_VERSION=2.32.0
ADD https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_JAVA_AGENT_VERSION}/opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar

COPY --from=builder /workspace/admin-app/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
