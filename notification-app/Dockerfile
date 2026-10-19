# ─────────────────────────────────────────────────────────────────────────────
# 1단계: 빌드 파일만 추린다 (캐시 판정 지점을 옮기는 장치)
#
# 🔴 **여러 Dockerfile(api-server · gateway · identity-app · product-app · skin-app ·
#    notification-app)에 같은 1·2단계가 복붙되어 있다.** 한 곳을 고치면 나머지도 같이 고칠 것.
#    Dockerfile 에는 include 가 없어 이 중복을 피할 수 없다.
#    **전체 근거와 실측치는 `api-server/Dockerfile` 의 주석에 있다 — 고치기 전에 그것을 읽을 것.**
#
# 요약: 이 스테이지 없이 `COPY services` 를 바로 하면 남의 모듈 소스 한 줄에도 의존성 전체가
# 재다운로드된다(~49초). "COPY 후 RUN rm" 은 안 통한다 — COPY 레이어 자체가 캐시 키다(#37).
# `-type f` 로 **파일만** 지우는 이유는 settings.gradle.kts 에 등재된 프로젝트가
# **빈 디렉터리라도 존재해야** 하기 때문이다(#30).
FROM eclipse-temurin:25-jdk AS buildfiles
WORKDIR /src
COPY . .
RUN find . -type d -name src -prune -exec rm -rf {} + \
 && find . -type f ! -name 'gradlew' ! -name 'gradlew.bat' \
           ! -name '*.gradle.kts' ! -name 'gradle.properties' ! -path './gradle/*' -delete

# ─────────────────────────────────────────────────────────────────────────────
# 2단계: 의존성을 레이어에 굽는다
#
# ⚠️ 빌드 컨텍스트는 이 디렉터리가 아니라 **저장소 루트**다 — notification-app 가 common/* 를
#    project(":...") 로 참조한다. compose 는 context: "." · dockerfile: "notification-app/Dockerfile".
FROM eclipse-temurin:25-jdk AS builder
WORKDIR /workspace
COPY --from=buildfiles /src .
RUN chmod +x ./gradlew

# ⚠️ 캐시 마운트(--mount=type=cache)로 바꾸지 말 것 — 마운트 내용물은 레이어에 남지 않아 CI 에서 효과가 0이다.
# ⚠️ 모듈 경로(:notification-app:)를 빼고 부르지 말 것 — 전 서브프로젝트의 의존성을 다 받는다.
RUN ./gradlew :notification-app:resolveDependencies --no-daemon

# ─────────────────────────────────────────────────────────────────────────────
# 3단계: 소스는 **자기 의존 그래프에 있는 것만**, 마지막에
#
# notification-app 의 build.gradle.kts 가 참조하는 것: notification-core · notification-admin · common:web · common:security · common:persistence.
# common:contract 는 직접 참조하지 않지만 common:web 이 api(project(":common:contract")) 로 끌고 오므로 필요하다.
# ⚠️ 의존을 추가하면 build.gradle.kts 와 **같은 커밋에서** 이 목록도 늘린다. 빠뜨리면 로컬 gradle 은
#    소스가 다 있어 멀쩡하고 **이미지 안에서만** "cannot find symbol" 로 죽는다.
COPY common/src ./common/src
COPY configuration/web ./configuration/web
COPY configuration/persistence ./configuration/persistence
COPY configuration/security ./configuration/security
# 회원 탈퇴 이벤트 소비(2026-10-15). ⚠️ 빠뜨리면 로컬·CI 는 통과하고 이미지 빌드에서만 죽는다.
COPY configuration/kafka ./configuration/kafka
COPY notification-app/src ./notification-app/src
# ⚠️ 하위 모듈(core·admin)의 소스도 가져온다 — 부모 src 만 복사하면 이미지 안에서만 "cannot find symbol" 로 죽는다.
COPY notification-app/notification-core/src ./notification-app/notification-core/src
COPY notification-app/notification-admin/src ./notification-app/notification-admin/src

# 🔴 여기서 `build`/`assemble` 을 돌리지 말 것 — `jar` 태스크가 *-plain.jar 를 하나 더 만들어
#    아래 COPY 의 *.jar 글로브가 둘을 매치하고 "last argument is not a directory" 로 실패한다.
RUN ./gradlew :notification-app:bootJar --no-daemon

FROM eclipse-temurin:25-jre

WORKDIR /app

ARG OTEL_JAVA_AGENT_VERSION=2.32.0
ADD https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_JAVA_AGENT_VERSION}/opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar

COPY --from=builder /workspace/notification-app/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
