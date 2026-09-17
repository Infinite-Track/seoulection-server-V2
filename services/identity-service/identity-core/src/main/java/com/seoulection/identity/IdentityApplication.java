package com.seoulection.identity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * identity 서비스 — 사용자·인증·법적동의. <b>토큰 발급의 유일한 소유자</b>다.
 *
 * <p>⚠️ {@code scanBasePackages} 를 {@code com.seoulection} 으로 넓힌 이유: 공통 라이브러리
 * ({@code com.seoulection.common.*} — 인증 필터·토큰 검증·Redis 저장소)가 이 앱의 패키지 밖에 있다.
 * 안 넓히면 <b>인증이 통째로 안 걸린 채 기동</b>한다.
 */
@SpringBootApplication(scanBasePackages = "com.seoulection")
public class IdentityApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdentityApplication.class, args);
    }
}
