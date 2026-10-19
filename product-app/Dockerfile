# ─────────────────────────────────────────────────────────────────────────────
# 1단계: 빌드 파일만 추린다 (캐시 판정 지점을 옮기는 장치)
#
# 이 스테이지의 산출물은 최종 이미지에 들어가지 않는다. 목적은 오직 하나 —
# **아래 의존성 레이어가 언제 깨질지를 통제**하는 것이다.
#
# 🔴 이 스테이지 없이 `COPY common`·`COPY services` 를 바로 하면, 남의 모듈 소스나
#    CLAUDE.md 한 줄만 바뀌어도 **의존성 전체가 재다운로드**된다(~49초). 004 Phase 0 에서
#    60s→11s 로 줄여놓은 것이 그대로 되돌아간다.
# 🔴 "COPY 한 뒤 RUN rm 으로 지우면 되지 않나"는 **안 통한다.** COPY 레이어 자체가 캐시 키라,
#    그 뒤에 지워도 이미 무효화가 확정된 뒤다. 별도 스테이지를 거쳐야만
#    `COPY --from` 이 **내용 기반 해시**로 판정한다(2026-09-03 실측).
#
# ⚠️ 남기는 것은 **Gradle 이 설정 단계에 읽는 것 전부, 그리고 그것뿐**이다:
#    gradlew(.bat) · gradle/** · *.gradle.kts · gradle.properties · 그리고 **빈 디렉터리 전부**.
#    디렉터리가 파일만큼 중요하다 — settings.gradle.kts 에 등재된 프로젝트는 디렉터리가 없으면
#    설정 단계에서 죽는다("Configuring project ':x' without an existing directory is not allowed").
#    그래서 `-type f` 로 **파일만** 지운다.
# ⚠️ 새 종류의 빌드 입력 파일(버전 카탈로그 gradle/libs.versions.toml 등)이 생기면 위 목록에
#    포함되는지 확인할 것. 빠지면 **조용히 지워져** "로컬은 되는데 이미지만 이상하다"가 된다.
# ⚠️ 이 구조는 `.dockerignore` 에 기대고 있다. 거기서 `build/` 를 빼면 컨텍스트가 1MB → 100MB 대로
#    뛰어 이 스테이지 비용이 수십 배가 된다(product-app/build 만 82MB).
#
# 실측(2026-09-03): 컨텍스트 1.01MB · 이 스테이지 ~1.2초 · 남는 것 파일 17 + 디렉터리 44.
# syntax=docker/dockerfile:1.7
FROM eclipse-temurin:25-jdk AS buildfiles
WORKDIR /src
COPY . .
RUN find . -type d -name src -prune -exec rm -rf {} + \
 && find . -type f ! -name 'gradlew' ! -name 'gradlew.bat' \
           ! -name '*.gradle.kts' ! -name 'gradle.properties' ! -path './gradle/*' -delete

# ─────────────────────────────────────────────────────────────────────────────
# 2단계: 의존성을 레이어에 굽는다
#
# ⚠️ 빌드 컨텍스트는 product-app/ 가 아니라 **저장소 루트**다(2026-09-01 변경).
#    Gradle 빌드 루트가 루트로 올라갔고 product-app 는 common/* 를 project(":...") 로 참조한다.
#    → compose·CI 의 context 를 "." 로, dockerfile 을 "product-app/Dockerfile" 로 지정한다.
FROM eclipse-temurin:25-jdk AS builder
# 어느 실행 모듈을 만들지 — product-catalog(사용자 조회) 또는 product-admin(어드민 쓰기).
# compose·CI 가 build.args 로 준다. 두 모듈은 Dockerfile 을 공유하고 이미지만 다르다.
ARG MODULE=product-catalog
WORKDIR /workspace
COPY --from=buildfiles /src .
RUN chmod +x ./gradlew

# 컨테이너 안에는 ~/.gradle 이 비어 있다. 이 RUN 이 만든 레이어에 그것을 구워야만 다음 빌드까지 남는다.
# ⚠️ 캐시 마운트(--mount=type=cache)로 바꾸지 말 것 — 마운트 내용물은 레이어에 남지 않고
#    BuildKit 의 캐시 exporter 도 그것만은 내보내지 않아, 매번 새 러너인 CI 에서는 효과가 0이다.
# ⚠️ 모듈 경로(:product-app:)를 빼고 부르지 말 것 — 전 서브프로젝트의 의존성을 다 받는다.
RUN --mount=type=secret,id=codeartifact_auth_token,env=CODEARTIFACT_AUTH_TOKEN \
    --mount=type=secret,id=codeartifact_maven_url,env=CODEARTIFACT_MAVEN_URL \
    CODEARTIFACT_USERNAME=aws ./gradlew :product-app:${MODULE}:resolveDependencies --no-daemon

# ─────────────────────────────────────────────────────────────────────────────
# 3단계: 소스는 **자기 의존 그래프에 있는 것만**, 마지막에
#
COPY common/src ./common/src
COPY configuration/web ./configuration/web
COPY configuration/persistence ./configuration/persistence
COPY configuration/security ./configuration/security
# 회원 탈퇴 이벤트 소비(2026-10-15). ⚠️ 빠뜨리면 로컬·CI 는 통과하고 이미지 빌드에서만 죽는다.
COPY configuration/kafka ./configuration/kafka
# ⚠️ 만들 모듈의 소스만 복사한다. 두 실행 모듈은 서로 참조하지 않으므로(settings.gradle.kts) 상대 소스는 필요 없다 —
#    복사하면 상대 모듈을 고칠 때마다 이 이미지의 캐시가 깨진다.
COPY product-app/${MODULE}/src ./product-app/${MODULE}/src

# 🔴 여기서 `build`/`assemble` 을 돌리지 말 것 — `jar` 태스크가 *-plain.jar 를 하나 더 만들어
#    아래 COPY 의 *.jar 글로브가 둘을 매치하고 "last argument is not a directory" 로 실패한다.
RUN --mount=type=secret,id=codeartifact_auth_token,env=CODEARTIFACT_AUTH_TOKEN \
    --mount=type=secret,id=codeartifact_maven_url,env=CODEARTIFACT_MAVEN_URL \
    CODEARTIFACT_USERNAME=aws ./gradlew :product-app:${MODULE}:bootJar --no-daemon

FROM eclipse-temurin:25-jre
ARG MODULE=product-catalog

WORKDIR /app

ARG OTEL_JAVA_AGENT_VERSION=2.32.0
ADD https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_JAVA_AGENT_VERSION}/opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar

COPY --from=builder /workspace/product-app/${MODULE}/build/libs/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
