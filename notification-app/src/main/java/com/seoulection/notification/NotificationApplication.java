package com.seoulection.notification;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 알림 서비스 — 신규 상품 알림(푸시).
 *
 * <p>⚠️ {@code scanBasePackages} 를 넓힌 이유: 공통 라이브러리({@code com.seoulection.common.*} —
 * 인증 필터·BaseEntity)가 이 앱의 패키지 밖에 있다. 안 넓히면 <b>인증이 통째로 안 걸린 채 기동</b>한다.
 *
 * <p>🔴 {@code @EnableScheduling} 이 없으면 신규 상품 스캔이 <b>영영 돌지 않는다.</b>
 * 기동도 되고 API 도 멀쩡해서 "알림이 안 온다"로만 나타난다.
 */
@SpringBootApplication(scanBasePackages = "com.seoulection")
@EnableScheduling
public class NotificationApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotificationApplication.class, args);
    }
}
