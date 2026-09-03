package com.seoulection.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA 감사 기능 활성화 — {@code BaseEntity} 의 생성·수정 시각을 자동으로 채운다.
 *
 * <p>🔴 <b>이 설정이 없으면 {@code BaseEntity} 를 상속해도 값이 조용히 null 로 남는다.</b>
 * 컴파일도 되고 저장도 되므로 <b>테스트로만</b> 잡힌다. 그래서 별도 클래스로 떼어 눈에 띄게 둔다.
 *
 * <p>⚠️ "누가" 정보를 채우는 {@code AuditorAware} 는 <b>두지 않는다</b>(명세 A-18).
 * 두는 순간 영속 계층이 인증 모듈에 의존하게 되고, 가입 요청은 인증 이전이라 첫 행부터 빈 값이 된다.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
