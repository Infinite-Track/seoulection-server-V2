package com.seoulection.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * 포드 하나가 <b>동시에</b> 하류로 넘기는 요청 수의 상한(app.gateway.concurrency).
 *
 * <p>가상 스레드로 바꾸면 Tomcat 스레드 200개라는 <b>우연한 상한</b>이 사라진다. 그 상한은 넘치면 거절하는 대신
 * 메모리가 차서 포드가 죽는 방식으로 작동했다(2026-10-29 부하테스트, OOMKilled). 이 설정이 그 자리를
 * <b>의도한 상한 + 빠른 거절(503)</b>로 바꾼다.
 *
 * <p>규칙은 위에서부터 처음 맞는 것 하나만 쓴다 — 라우트와 같은 방식이다. 어디에도 안 맞으면 {@code defaultLimit}.
 * 규칙마다 따로 센다(로그인이 몰려도 상품 조회 몫을 먹지 않는다).
 *
 * @param enabled      끄면 상한 없이 통과시킨다(장애 때 원인 분리용).
 * @param defaultLimit 규칙에 안 맞는 경로들이 함께 쓰는 상한.
 * @param rules        경로별 예외. {@code path} 는 {@code PathPattern} 문법(예: {@code /api/v1/auth/**}).
 */
@ConfigurationProperties("app.gateway.concurrency")
public record ConcurrencyLimitProperties(boolean enabled, int defaultLimit, List<Rule> rules) {

    public ConcurrencyLimitProperties {
        rules = rules == null ? List.of() : List.copyOf(rules);
        if (defaultLimit <= 0) {
            throw new IllegalArgumentException("app.gateway.concurrency.default-limit 은 1 이상이어야 한다: " + defaultLimit);
        }
    }

    public record Rule(String name, List<String> paths, int limit) {
        public Rule {
            paths = paths == null ? List.of() : List.copyOf(paths);
            if (name == null || name.isBlank() || paths.isEmpty() || limit <= 0) {
                throw new IllegalArgumentException("동시 요청 규칙은 name·paths·limit(1 이상)이 모두 있어야 한다: " + name);
            }
        }
    }
}
