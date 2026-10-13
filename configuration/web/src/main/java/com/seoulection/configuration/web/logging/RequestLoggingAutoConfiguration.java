package com.seoulection.configuration.web.logging;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * {@link RequestLoggingFilter} 를 서블릿 필터로 등록한다.
 *
 * <p><b>왜 자동 설정인가:</b> 앱마다 컴포넌트 스캔 범위가 다르다(게이트웨이는 자기 패키지와
 * {@code configuration.security} 만 본다). 스캔에 기대면 어떤 앱에서는 조용히 빠진다 —
 * 이 모듈에 의존하기만 하면 붙도록 {@code JpaAuditingAutoConfiguration} 과 같은 방식을 쓴다.
 *
 * <p>순서는 필터 클래스의 {@code @Order}(HIGHEST_PRECEDENCE + 10)를 Boot 가 그대로 쓴다.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class RequestLoggingAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    RequestLoggingFilter requestLoggingFilter() {
        return new RequestLoggingFilter();
    }
}
