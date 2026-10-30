package com.seoulection.gateway.adapter.in.filter;

import com.seoulection.configuration.security.ApiResponseErrorWriter;
import com.seoulection.gateway.config.ConcurrencyLimitProperties;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;

/**
 * 동시에 처리 중인 요청 수가 상한을 넘으면 <b>기다리지 않고 바로</b> 503 을 돌려준다({@link ConcurrencyLimitProperties}).
 *
 * <p><b>왜 기다리지 않나:</b> 줄을 세우면 기다리는 요청의 객체가 그대로 살아 있어 힙이 찬다 — 2026-10-30 soak 에서
 * 처리 중이던 요청 객체가 Tenured 로 승격되며 힙이 분당 ~5Mi 씩 커졌다. 넘친 요청은 빨리 실패시키는 게 받은 요청을 지킨다.
 *
 * <p>순서: 요청 로그(HIGHEST+10) <b>뒤</b>라 거절도 로그에 남고, Security <b>앞</b>이라 토큰 검증(Redis)도 하기 전에 끊는다.
 *
 * <p>⚠️ 상한은 <b>포드당</b>이다. 포드가 2개면 경로 전체로는 두 배까지 들어간다.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class ConcurrencyLimitFilter extends OncePerRequestFilter {

    static final String DEFAULT_RULE = "default";
    static final String RETRY_AFTER_SECONDS = "1";

    private final boolean enabled;
    private final List<Bucket> rules;
    private final Bucket fallback;
    private final ApiResponseErrorWriter errorWriter;

    public ConcurrencyLimitFilter(ConcurrencyLimitProperties properties, ApiResponseErrorWriter errorWriter,
                                  MeterRegistry meterRegistry) {
        this.enabled = properties.enabled();
        this.errorWriter = errorWriter;
        PathPatternParser parser = PathPatternParser.defaultInstance;
        List<Bucket> buckets = new ArrayList<>();
        for (ConcurrencyLimitProperties.Rule rule : properties.rules()) {
            buckets.add(new Bucket(rule.name(), rule.paths().stream().map(parser::parse).toList(),
                    rule.limit(), meterRegistry));
        }
        this.rules = List.copyOf(buckets);
        this.fallback = new Bucket(DEFAULT_RULE, List.of(), properties.defaultLimit(), meterRegistry);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // 관리 포트(actuator)는 하류로 가지 않는다 — 몰려도 지표·프로브는 살아 있어야 한다
        return !enabled || request.getRequestURI().startsWith("/actuator");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Bucket bucket = bucketFor(request);
        if (!bucket.permits.tryAcquire()) {
            bucket.rejected.increment();
            log.warn("동시 요청 상한 초과로 거절: rule={} limit={} {} {}",
                    bucket.name, bucket.limit, request.getMethod(), request.getRequestURI());
            response.setHeader("Retry-After", RETRY_AFTER_SECONDS);
            errorWriter.write(response, HttpStatus.SERVICE_UNAVAILABLE, "TOO_BUSY",
                    "We're a little busy right now. Please try again in a moment.");
            return;
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            bucket.permits.release();
        }
    }

    Bucket bucketFor(HttpServletRequest request) {
        PathContainer path = PathContainer.parsePath(request.getRequestURI());
        for (Bucket rule : rules) {
            for (PathPattern pattern : rule.patterns) {
                if (pattern.matches(path)) {
                    return rule;
                }
            }
        }
        return fallback;
    }

    static final class Bucket {
        final String name;
        final List<PathPattern> patterns;
        final int limit;
        final Semaphore permits;
        final Counter rejected;

        Bucket(String name, List<PathPattern> patterns, int limit, MeterRegistry registry) {
            this.name = name;
            this.patterns = patterns;
            this.limit = limit;
            this.permits = new Semaphore(limit);
            this.rejected = Counter.builder("gateway.concurrency.rejected")
                    .description("동시 요청 상한을 넘어 503 으로 거절한 요청 수")
                    .tag("rule", name).register(registry);
            Gauge.builder("gateway.concurrency.in_flight", permits, p -> limit - p.availablePermits())
                    .description("지금 처리 중인 요청 수").tag("rule", name).register(registry);
            Gauge.builder("gateway.concurrency.limit", () -> limit)
                    .description("동시 요청 상한").tag("rule", name).register(registry);
        }
    }
}
