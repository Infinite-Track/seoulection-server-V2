package com.seoulection.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * JPA 감사 기능 활성화 — {@code BaseEntity} 의 생성·수정 시각을 자동으로 채운다.
 *
 * <p>🔴 <b>이 설정이 없으면 {@code BaseEntity} 를 상속해도 값이 조용히 null 로 남는다.</b>
 * 컴파일도 되고 저장도 되므로 <b>테스트로만</b> 잡힌다. 그래서 별도 클래스로 떼어 눈에 띄게 둔다.
 *
 * <p>현재는 시각만 기록하므로 {@code AuditorAware} 빈이 필요하지 않다.
 * 작성자·수정자 추적을 도입하면 인증 컨텍스트를 조회하는 구현체를 이 애플리케이션 설정에서
 * 등록한다. 공통 영속성 모듈에는 인증 의존을 추가하지 않는다.
 * 익명 요청과 배치 작업에서 사용할 주체 정책도 애플리케이션이 결정한다.
 */
@Configuration
@EnableJpaAuditing
public class JpaAuditingConfig {
}
