package com.seoulection.identity.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** outbox 릴레이({@code OutboxRelayScheduler})용. 이게 없으면 {@code @Scheduled} 가 <b>조용히 안 돈다.</b> */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class IdentitySchedulingConfig {
}
