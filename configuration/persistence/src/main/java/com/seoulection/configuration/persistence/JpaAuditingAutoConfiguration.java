package com.seoulection.configuration.persistence;

import jakarta.persistence.EntityManager;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA 감사 활성화 — {@link BaseEntity}·{@code @LastModifiedDate} 가 시각을 자동으로 채운다.
 *
 * <p>🔴 <b>이 설정이 없으면 값이 조용히 null 로 남는다.</b> 컴파일도 저장도 성공하므로 테스트로만 잡힌다 —
 * identity 를 분리하면서 서비스마다 두던 {@code JpaAuditingConfig} 를 빠뜨려 실제로 겪었다(2026-09-02).
 * 그래서 서비스가 복사해 두는 대신 <b>자동 설정</b>으로 붙인다: 이 모듈에 의존하고 JPA 가 클래스패스에 있으면
 * 켜진다. 서비스 쪽 {@code @EnableJpaAuditing} 은 필요 없다.
 *
 * <p>조건: JPA 가 클래스패스에 있을 때만(gateway 처럼 DB 가 없는 서비스에서는 아무것도 하지 않는다).
 * 서비스가 직접 {@code @EnableJpaAuditing} 을 두면(예: {@code AuditorAware} 를 함께 등록) 이쪽은 물러난다 —
 * 두 번 켜면 감사 핸들러 빈이 중복 등록되어 기동이 실패한다.
 *
 * <p>현재는 시각만 기록하므로 {@code AuditorAware} 빈이 필요하지 않다. 작성자·수정자 추적을 도입하면
 * 인증 컨텍스트를 조회하는 구현체를 <b>실행 앱</b>에 등록한다 — 이 모듈은 인증을 모른다.
 */
@AutoConfiguration
@ConditionalOnClass(EntityManager.class)
@ConditionalOnMissingBean(name = "jpaAuditingHandler")
@EnableJpaAuditing
public class JpaAuditingAutoConfiguration {
}
