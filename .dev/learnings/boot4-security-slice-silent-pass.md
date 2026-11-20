# Boot 4: `@WebMvcTest`에 Security 자동설정이 없다 (테스트가 조용히 초록으로 통과)

**발견**: 2026-07-13, SEOUL-81(JWT 전환) Phase 1. 근거는 전부 jar 실물 확인.

## 증상 — "안 깨지는 게 증상이다"

`spring-boot-starter-security`를 `build.gradle.kts`에 추가했다.
Boot 3 경험상 **기존 컨트롤러 테스트가 401로 우수수 깨질 것**을 예상했다.

```bash
./gradlew test --rerun-tasks
# 총 25개, 실패 0개  ← ???
```

**하나도 안 깨졌다.** 이건 "운이 좋았다"가 아니라 **Security가 슬라이스에 아예 안 걸려 있다**는 뜻이다.
그대로 두면 나중에 인증 테스트를 짜도 **Security 없이 통과**한다 — 가장 위험한 종류의 초록불.

## 원인

Boot 4의 `@WebMvcTest` 슬라이스가 불러오는 자동설정 목록에 **security가 한 줄도 없다.**

```bash
J=$(find ~/.gradle/caches -name "spring-boot-webmvc-test-4.1.0.jar" | head -1)
unzip -p "$J" META-INF/spring/org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureWebMvc.imports
```
```
org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration
org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration
org.springframework.boot.servlet.autoconfigure.HttpEncodingAutoConfiguration
org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration
org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration
optional:org.springframework.boot.http.converter.autoconfigure.HttpMessageConvertersAutoConfiguration
optional:org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration
```
→ **security 없음.** Boot 3에선 `SecurityAutoConfiguration`이 이 목록에 있었다.

`spring-boot-security-test-autoconfigure` 같은 별도 모듈을 찾아봤지만 **존재하지 않는다**(해석 실패).
(#9의 `@DataMongoTest` 사례와 달리, 여기선 "빠진 모듈을 추가"하는 해법이 없다.)

## 해결 — 자동설정을 명시적으로 끌어온다

Boot 4에서 security 자동설정 클래스도 **패키지가 이동**했다:

| | |
|---|---|
| ❌ 구 3.x | `org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration` |
| ✅ Boot 4 | `org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration` |
| ✅ Boot 4 | `org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterAutoConfiguration` |
| ✅ Boot 4 | `org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration` |

(근거: `spring-boot-security-4.1.0.jar`의 `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`)

슬라이스 테스트에서 Security를 실제로 태우려면:

```java
@WebMvcTest(SkinAnalysisController.class)
@Import(SecurityConfig.class)                    // 우리 필터체인
@ImportAutoConfiguration({                        // Boot의 security 자동설정 (슬라이스가 안 넣어주므로 직접)
        SecurityAutoConfiguration.class,
        SecurityFilterAutoConfiguration.class,
})
class SkinAnalysisControllerTest { ... }
```

**대안(더 안전)**: 인증 경로 검증만큼은 `@SpringBootTest + @AutoConfigureMockMvc`로 간다.
전체 컨텍스트라 자동설정이 정상 적용되고, "슬라이스가 뭘 빼먹었나"를 고민할 필요가 없다.
슬라이스의 속도 이점보다 **"인증이 실제로 걸렸는지"의 확실성**이 중요하다.

## 재발 방지 규칙

- **보안 테스트는 상태코드만 단언하지 말 것.** 401이 나오는지가 아니라 **본문·헤더까지** 본다.
  Security가 아예 안 걸려도 200이 나오지 401이 나오진 않으니, 역으로 **"200이 나오면 안 되는 요청이 200인지"** 를 반드시 확인한다.
- 슬라이스에 뭐가 로드되는지 의심되면 `*.imports` 파일을 직접 열어본다(위 명령).
- `.claude/rules/likely-mistakes.md`에 한 줄 추가함.
