package com.seoulection.skin.adapter.out.persistence.jpa;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.SkinReportSource;
import com.seoulection.skin.domain.vo.CategoryScore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;

/**
 * 가공 리포트(Postgres)의 <b>영속성 엔티티</b>. 순수 도메인 {@link SkinReport}과 분리해
 * JPA/jsonb 매핑 관심사를 이 클래스에 가둔다(도메인은 영속 기술을 모른다).
 *
 * <p>{@code categories}는 jsonb 한 컬럼에 통째 저장한다. SQL 필터가 필요해지기 전까진 컬럼으로 펼치지 않는다.
 * 항목에 label 은 없다(V14 에서 걷어냈다 — 응답을 만들 때 enum 이 붙인다). V14 이전에 저장된 행에 label 이 남아 있어도
 * {@link CategoryScore} 가 모르는 필드라 역직렬화에서 무시된다.
 * Hibernate가 클래스패스의 Jackson 3로 직렬화한다({@code @JdbcTypeCode(JSON)}).
 */
@Entity
@Table(name = "skin_report")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SkinReportJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;            // 로그인 사용자(users.id). 로그인 필수라 not null.

    @Column
    private String rawId;           // Mongo skin_analysis_raw _id. 원본 없는 Mock 경로는 null.

    @Column
    private String provider;        // 리포트를 만든 분석기: ailabtools / model / mock. 설문만 리포트는 null(V21).

    @Column
    private String modelVersion;    // 자체 모델 버전. 외부 API·Mock 은 null.

    @Column
    private String skinTypeCode;    // 머신 코드(예: "normal"). 모델 경로는 설문에서 오며 모름·무응답이면 null.

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private List<CategoryScore> categories;     // 사진으로 잰 지표 스냅샷(분석기가 준 것만)

    @Column(nullable = false)
    private Instant analyzedAt;

    /** null 허용 — 프론트가 선명도를 안 보낸 분석은 추천 계산이 어드민 기본값으로 대신한다. */
    @Column
    private Double photoSharpness;

    /** 사진 분석(PHOTO)인지 설문만(SURVEY)인지(V21). 설문만이면 categories가 빈 목록이다. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private SkinReportSource source;

    @Column(nullable = false)
    private int expiredReminderSequence;

    private Instant expiredLastSentAt;

    private SkinReportJpaEntity(Long id, Long userId, String rawId, String provider, String modelVersion,
                                String skinTypeCode, List<CategoryScore> categories, Instant analyzedAt,
                                Double photoSharpness, SkinReportSource source) {
        this.id = id;
        this.userId = userId;
        this.rawId = rawId;
        this.provider = provider;
        this.modelVersion = modelVersion;
        this.skinTypeCode = skinTypeCode;
        this.categories = categories;
        this.analyzedAt = analyzedAt;
        this.photoSharpness = photoSharpness;
        this.source = source;
        this.expiredReminderSequence = 0;
    }

    static SkinReportJpaEntity fromDomain(SkinReport r) {
        return new SkinReportJpaEntity(r.id(), r.userId(), r.rawId(), r.provider(), r.modelVersion(),
                r.skinTypeCode(), r.categories(), r.analyzedAt(), r.photoSharpness(), r.source());
    }

    SkinReport toDomain() {
        return new SkinReport(id, userId, rawId, provider, modelVersion, skinTypeCode, categories,
                analyzedAt, photoSharpness, source);
    }

    public void markExpiredReminderSent(Instant sentAt) {
        this.expiredReminderSequence++;
        this.expiredLastSentAt = sentAt;
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public Instant getAnalyzedAt() { return analyzedAt; }
    public int getExpiredReminderSequence() { return expiredReminderSequence; }
}
