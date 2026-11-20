# Spring Boot 4 패키지 이동 (3.x import 가 안 통함)

## 증상
Spring Initializr로 받은 Boot 4.1.0 프로젝트에서 테스트 컴파일 실패:
```
error: package org.springframework.boot.test.autoconfigure.web.servlet does not exist
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
```
3.x 기준으로 알던 import 경로가 더 이상 존재하지 않음.

## 원인
Spring Boot 4에서 모듈/패키지가 대거 재편됨. 웹 MVC 관련 테스트 슬라이스가
별도 모듈(`spring-boot-webmvc-test`)로 분리되고 패키지도 이동.
- 캐시 jar 확인: `WebMvcTest.class`는 `spring-boot-webmvc-test-4.1.0.jar` 안의
  `org/springframework/boot/webmvc/test/autoconfigure/WebMvcTest.class`에 있었음.

## 해결
import 경로 교체:
```
- org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest   (구 3.x)
+ org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest         (Boot 4)
```
의존성도 마찬가지: `spring-boot-starter-web` → `spring-boot-starter-webmvc`.

## 재발 방지 규칙
- **Boot 4에선 import를 기억으로 쓰지 말 것.** 못 찾으면 캐시 jar에서 클래스 위치를 직접 확인:
  ```bash
  for j in $(find ~/.gradle/caches/modules-2 -name "*.jar"); do \
    unzip -l "$j" 2>/dev/null | grep -q "WebMvcTest.class" && echo "$j"; done
  ```
- 이 규칙은 `.claude/rules/spring.md`의 "버전 함정" 섹션에도 박아둠.
