package com.seoulection.notification.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * 🔴 이 설정이 없으면 {@code BaseEntity} 를 상속해도 시각이 조용히 null 로 남는다.
 * 컴파일도 저장도 성공하므로 테스트로만 잡힌다. 서비스마다 필요하다 — 다른 배포 단위라 공유되지 않는다.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
