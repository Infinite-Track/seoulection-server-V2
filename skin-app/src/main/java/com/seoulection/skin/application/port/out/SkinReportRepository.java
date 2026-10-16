package com.seoulection.skin.application.port.out;

import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.vo.ModelAnalysisResult;

import java.util.List;
import java.util.Optional;

/**
 * 가공 리포트 저장소 <b>포트</b>(도메인이 정의하는 계약). JPA·jsonb 같은 기술은 여기 없다.
 * 구현(어댑터)은 {@code infrastructure.persistence.jpa.SkinReportRepositoryImpl}.
 *
 * <p>도메인·application은 이 인터페이스만 보고, 저장 기술을 갈아도 이 계약은 불변이다.
 */
public interface SkinReportRepository {

    SkinReport save(SkinReport report);

    Optional<SkinReport> findById(Long id);

    /**
     * 이 사용자의 <b>가장 최근</b> 리포트. "내 피부 프로필"은 이력 전체가 아니라 현재 상태이므로 하나만 본다.
     *
     * <p>가입만 하고 아직 분석하지 않은 사용자는 <b>빈 값</b>이다 — 오류가 아니라 정상 상태다.
     */
    Optional<SkinReport> findLatestByUserId(Long userId);

    /**
     * 모델 워커의 결과를 기존 리포트에 붙인다(비동기 경로의 완료 이벤트). 리포트가 없으면 예외 — 요청 행이 가리키는
     * 리포트가 사라진 것은 정상 경로에서 생길 수 없다(탈퇴면 요청도 같이 지워진다).
     */
    void attachModelResult(Long reportId, ModelAnalysisResult result);

    /** 회원 탈퇴 — 이 사용자의 리포트가 가리키는 원본(Mongo) id 들. 원본 없는 리포트(Mock)는 빠진다. */
    List<String> findRawIdsByUserId(Long userId);

    /** 회원 탈퇴 — 이 사용자의 리포트를 전부 지운다. 멱등. @return 지운 건수 */
    int deleteAllByUserId(Long userId);
}
