import io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension

// 전 프로젝트 공통 규약만 둔다.
//
// 🔴 **여기 둘 것과 두지 말 것의 기준:**
//    ✅ 버전 관리(BOM)와 도구(Lombok·JUnit) — 아무 "능력"도 주지 않는다.
//    ❌ 능력을 주는 의존(security·jpa·redis·webmvc) — 여기 두면 **그걸 쓰면 안 되는 모듈도 쓸 수 있게 된다.**
//       예: common/persistence 는 인증을 몰라야 하는데(명세 A-18), Security 가 클래스패스에 없어서
//       지금은 **컴파일이 그걸 강제**한다. 루트로 올리면 그 강제가 사라진다.
plugins {
    id("org.springframework.boot") version "4.1.0" apply false
    id("io.spring.dependency-management") version "1.1.7" apply false
}

// 버전은 한 곳에서만. ⚠️ 이전에는 이 문자열이 build 파일 8곳에 흩어져 있어
//    올릴 때 하나만 놓치면 모듈마다 버전이 갈릴 수 있었다(컴파일로는 안 드러난다).
val bootVersion = "4.1.0"

subprojects {
    apply(plugin = "java")
    apply(plugin = "io.spring.dependency-management")

    repositories {
        mavenCentral()
        System.getenv("CODEARTIFACT_MAVEN_URL")?.let { endpoint ->
            maven {
                name = "seoulectionCodeArtifact"
                url = uri(endpoint)
                credentials {
                    username = System.getenv("CODEARTIFACT_USERNAME") ?: "aws"
                    password = System.getenv("CODEARTIFACT_AUTH_TOKEN")
                }
            }
        }
    }

    // Spring 의존성 버전표. 각 모듈은 버전 없이 이름만 적는다.
    the<DependencyManagementExtension>().imports {
        mavenBom("org.springframework.boot:spring-boot-dependencies:$bootVersion")
    }

    dependencies {
        // 도구 — 능력이 아니라서 전 모듈에 줘도 경계가 무너지지 않는다.
        "compileOnly"("org.projectlombok:lombok")
        "annotationProcessor"("org.projectlombok:lombok")
        "testCompileOnly"("org.projectlombok:lombok")
        "testAnnotationProcessor"("org.projectlombok:lombok")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    // ⚠️ 이게 없으면 테스트가 하나도 발견되지 않는다("did not discover any tests").
    tasks.withType<Test> {
        useJUnitPlatform()

        // 테스트 전용 JWT 시크릿(운영 키 아님). 운영과 **동일한 주입 경로**를 그대로 태운다 —
        // jwt.secret 에 기본값이 없어야 하므로(미주입 시 기동 실패) 테스트도 환경변수로 준다. HS256이라 32바이트 이상.
        // ⚠️ 모듈이 늘 때마다 빠뜨리기 쉬워 루트로 올렸다(2026-09-02). 빠뜨리면 그 모듈의 모든
        //    @SpringBootTest 가 "Could not resolve placeholder 'jwt.secret'" 로 죽는다.
        environment("JWT_SECRET", "test-only-secret-key-not-for-production-32b+")
        // 공통 Kafka 설정의 ${KAFKA_BOOTSTRAP_SERVERS} 자리표시자용 기본값. Kafka 를 띄우는 모듈은 Testcontainers 가 덮어쓴다.
        // ⚠️ 여기서 spring.kafka.listener.auto-startup=false 를 전 모듈에 주지 말 것 — 회원 탈퇴 소비 통합 테스트
        //    (product·skin·notification 의 UserDeletedEventConsumerTest)가 실제 브로커로 리스너 기동을 검증한다.
        environment("KAFKA_BOOTSTRAP_SERVERS", "localhost:9092")
    }

    // 의존성만 미리 해석해 Docker 레이어에 굽는 용도(각 서비스 Dockerfile 2단계).
    // ⚠️ 도구 태스크라 어떤 "능력"도 주지 않으므로 루트에 둬도 모듈 경계가 무너지지 않는다.
    //    이전에는 api-server 에만 있어서, 서비스가 늘 때마다 Dockerfile 이 없는 태스크를 부를 뻔했다.
    tasks.register("resolveDependencies") {
        doLast {
            listOf("compileClasspath", "runtimeClasspath", "annotationProcessor")
                .forEach { configurations.getByName(it).resolve() }
        }
    }

    // 🔴 파라미터 이름을 클래스 파일에 남긴다.
    //    Spring Boot 플러그인은 이 옵션을 자동으로 붙여 주지만 `java-library` 모듈은 못 받는다.
    //    그 상태로 컨트롤러가 라이브러리 모듈에 들어가면 @PathVariable·@RequestParam 이
    //    이름을 못 찾아 **엔드포인트가 통째로 깨진다**(400 INVALID_INPUT,
    //    "Name for argument of type [java.lang.String] not specified").
    //    ⚠️ 컴파일도 되고 기동도 되고 슬라이스 테스트도 통과한다 — 실제로 호출해야 드러난다
    //       (2026-09-03, identity 분리 후 GET /api/v1/legal/{document} 가 그렇게 깨져 있었다).
    tasks.withType<JavaCompile> {
        options.compilerArgs.add("-parameters")
    }

    // Java 25(LTS) 고정 — 2026-09-07 에 17 에서 올렸다.
    // 🔴 여기만 바꾸면 절반이다. 같이 바뀌어야 하는 곳: 각 서비스 Dockerfile 의 eclipse-temurin 태그
    //    (buildfiles·builder·런타임 jre 3줄씩)와 .github/workflows/ci.yml 의 java-version.
    //    Dockerfile 을 빠뜨리면 **CI 는 통과하고 이미지 빌드에서만** 터진다(빌더의 JDK 가 toolchain 을 못 찾는다).
    // ⚠️ 모듈의 build.gradle.kts 에 java { toolchain { } } 을 다시 두지 말 것 — 여기 값을 덮어써서
    //    그 모듈만 옛 버전으로 남는다(2026-09-11, product·skin 이 17 로 남아 있었다).
    extensions.configure<JavaPluginExtension> {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }
}
