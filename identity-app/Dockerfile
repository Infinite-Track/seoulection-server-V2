# ─────────────────────────────────────────────────────────────────────────────
# 1단계: 빌드 파일만 추린다 (캐시 판정 지점을 옮기는 장치)
#
# 🔴 **세 Dockerfile(api-server · gateway · identity-app)에 같은 1·2단계가 복붙되어 있다.**
#    한 곳을 고치면 나머지도 같이 고칠 것. Dockerfile 에는 include 가 없어 이 중복을 피할 수 없다.
#    **전체 근거와 실측치는 `api-server/Dockerfile` 의 주석에 있다 — 고치기 전에 그것을 읽을 것.**
#
# 요약: 이 스테이지 없이 `COPY services` 를 바로 하면 남의 모듈 소스 한 줄에도 의존성 전체가
# 재다운로드된다(~49초). `-type f` 로 파일만 지우는 이유는 settings.gradle.kts 에 등재된
# 프로젝트가 **빈 디렉터리라도 존재해야** 하기 때문이다.
FROM eclipse-temurin:25-jdk AS buildfiles
WORKDIR /src
COPY . .
RUN find . -type d -name src -prune -exec rm -rf {} + \
 && find . -type f ! -name 'gradlew' ! -name 'gradlew.bat' \
           ! -name '*.gradle.kts' ! -name 'gradle.properties' ! -path './gradle/*' -delete

# ─────────────────────────────────────────────────────────────────────────────
# 2단계: 의존성을 레이어에 굽는다
#
# ⚠️ 빌드 컨텍스트는 이 디렉터리가 아니라 **저장소 루트**다 — identity 가 common/* 를
#    project(":...") 로 참조한다.
#    compose·CI 는 context: "." · dockerfile: "identity-app/Dockerfile".
FROM eclipse-temurin:25-jdk AS builder
WORKDIR /workspace
COPY --from=buildfiles /src .
RUN chmod +x ./gradlew

# ⚠️ 조립 모듈(identity-core)을 지정한다 — identity-auth 는 그 의존으로 따라온다.
RUN ./gradlew :identity-app:identity-core:resolveDependencies --no-daemon

# ─────────────────────────────────────────────────────────────────────────────
# 3단계: 소스는 자기 의존 그래프에 있는 것만, 마지막에
#
# ⚠️ identity 는 common 셋을 다 쓴다: web(ApiResponse) · persistence(BaseEntity) ·
#    security(토큰 검증·인증 필터). experiment 만 쓰지 않는다.
# ⚠️ identity-app 는 2모듈이 서로 물려 있어 디렉터리째 가져온다 — 자기 서비스 안이므로
#    남의 모듈 오염이 아니다(다른 서비스의 소스는 여전히 들어오지 않는다).
COPY common/src ./common/src
COPY configuration/web ./configuration/web
COPY configuration/persistence ./configuration/persistence
COPY configuration/security ./configuration/security
# 회원 탈퇴 이벤트 발행(2026-10-14). ⚠️ 빠뜨리면 로컬·CI 는 통과하고 이미지 빌드에서만 죽는다.
COPY configuration/kafka ./configuration/kafka
COPY identity-app ./identity-app

# 🔴 `build`/`assemble` 을 돌리지 말 것 — *-plain.jar 가 하나 더 생겨 아래 *.jar 글로브가 깨진다.
RUN ./gradlew :identity-app:identity-core:bootJar --no-daemon

FROM eclipse-temurin:25-jre

WORKDIR /app

ARG OTEL_JAVA_AGENT_VERSION=2.32.0
ADD https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v${OTEL_JAVA_AGENT_VERSION}/opentelemetry-javaagent.jar /otel/opentelemetry-javaagent.jar

COPY --from=builder /workspace/identity-app/identity-core/build/libs/*.jar app.jar

EXPOSE 8083

ENTRYPOINT ["java", "-jar", "app.jar"]
