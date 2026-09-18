package com.seoulection.configuration.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;

/**
 * 영속 엔티티의 <b>생성·수정 시각</b>을 자동으로 기록하는 공용 상위 타입.
 *
 * <p><b>왜 자동인가:</b> 손으로 채우면 새 저장 경로가 생길 때마다 빠뜨릴 수 있고,
 * <b>빠뜨려도 아무 증상이 없다</b> — 값이 null 인 채로 저장이 성공한다. 자동으로 두면 그 실수가 불가능해진다.
 *
 * <p>이 타입은 JPA 의존이 허용되는 영속성 공통 모듈에 속한다.
 * Audit 필드와 어노테이션·Listener는 함께 관리하지만, {@code @EnableJpaAuditing} 설정은
 * 각 실행 애플리케이션이 소유한다.
 *
 * <p>이 기본 타입은 시각만 기록한다. 작성자·수정자가 필요한 경우 별도 선택형 타입에
 * {@code @CreatedBy}·{@code @LastModifiedBy}를 둔다. 공통 모듈은 Spring Data의
 * {@code AuditorAware} 계약을 사용하고, SecurityContext에서 로그인 계정을 얻는 구현체와
 * 빈 등록은 실행 애플리케이션이 담당한다. 익명 요청·배치 작업의 주체 정책도 앱이 결정한다.
 *
 * <p>삭제 여부·삭제 시각은 모든 엔티티의 공통 속성이 아니므로 이 타입에 넣지 않는다.
 * 필요한 영속 엔티티나 별도 선택형 타입에서 관리한다.
 *
 * <p>🔴 <b>순수 도메인 엔티티({@code domain.entity})가 이걸 상속하면 안 된다.</b>
 * 상속하는 순간 도메인이 JPA 를 import 하게 되어 "도메인은 기술 무의존"이라는 원칙이 깨진다.
 * 상속하는 것은 {@code infrastructure.persistence} 의 영속 엔티티({@code *JpaEntity})뿐이다.
 *
 * <p>⚠️ <b>이것만으로는 동작하지 않는다.</b> 애플리케이션에서 JPA 감사 기능을 켜야 한다
 * ({@code @EnableJpaAuditing}). 안 켜면 상속해도 값이 <b>조용히 null 로 남는다</b> —
 * 컴파일도 되고 저장도 되므로 테스트로만 잡힌다.
 *
 * <p>🔴 <b>도메인 객체로부터 영속 엔티티를 매번 새로 만들어 저장하는 매핑</b>
 * ({@code repository.save(Entity.fromDomain(domain))})에는 <b>그대로 쓸 수 없다.</b>
 * 그 패턴은 detached 엔티티를 만들어 넘기는데, {@code fromDomain} 이 생성 시각을 채울 방법이 없어
 * merge 과정에서 <b>메모리상의 값이 null 로 덮인다</b>. DB 값은 {@code updatable = false} 덕에 보존되지만,
 * {@code save()} 가 <b>돌려주는 객체</b>의 생성 시각이 null 이 된다.
 * (2026-09-01 실측으로 확인 — 테스트로만 드러났다.)
 * <p>→ 그런 매핑을 쓰는 엔티티는 <b>생성 시각을 도메인이 계속 들고</b>, 이 상위 타입 대신
 * 수정 시각만 자기 필드로 두는 편이 안전하다. 새로 만드는 엔티티(도메인이 생성 시각을 모르는 경우)는
 * 이 상위 타입을 그대로 쓰면 된다.
 *
 * <p>⚠️ 시각 타입은 {@link Instant} 다. {@code LocalDateTime} 을 쓰지 말 것 —
 * 시간대가 빠져 서버 시간대가 바뀌면 과거 값의 의미가 달라진다. (이 저장소의 기존 컬럼도 전부 Instant 다.)
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    /**
     * 행이 만들어진 시각. {@code updatable = false} 라 이후 저장에서 덮이지 않는다.
     *
     * <p>⚠️ <b>컬럼은 nullable 이어야 한다.</b> 이 컬럼이 생기기 전에 만들어진 행이 이미 있으므로,
     * {@code not null} 로 두면 기존 데이터가 있는 저장소에서 스키마 변경이 실패한다.
     * null = "이 컬럼 생기기 전에 만들어진 행".
     */
    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    /** 마지막으로 <b>데이터가 실제로 바뀐</b> 시각. 조회만으로는 갱신되지 않는다. */
    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
