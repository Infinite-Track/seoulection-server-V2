package com.seoulection.identity.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA 감사 활성화 — {@code BaseEntity}·{@code @LastModifiedDate} 가 시각을 자동으로 채운다.
 *
 * <p>🔴 <b>이 설정이 없으면 값이 조용히 null 로 남는다.</b> 컴파일도 저장도 성공하므로 테스트로만 잡힌다 —
 * 실제로 identity 를 분리하면서 이 클래스를 빠뜨려 `AuditTimestampTest` 가 "not to be null" 로 실패했다(2026-09-02).
 *
 * <p>⚠️ 서비스마다 필요하다. api-server 에 같은 클래스가 있지만 <b>다른 배포 단위라 공유되지 않는다.</b>
 * 현재는 시각만 기록하므로 {@code AuditorAware} 빈이 필요하지 않다.
 * 작성자·수정자 추적이 필요하면 인증 컨텍스트를 조회하는 구현체를 이 실행 앱에 등록한다.
 * 가입처럼 인증 이전에 수행되는 요청의 주체 정책도 앱이 결정하며 공통 모듈은 인증을 모른다.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
