package com.seoulection.userdeletion.application.service;

import com.seoulection.feedback.application.port.out.FeedbackRepository;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.port.out.SkinAnalysisRawRepository;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.survey.application.port.out.SurveyAnswerRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 회원 탈퇴(identity 의 {@code identity.user.deleted.v1})를 받아 이 서비스가 가진 그 사용자의 데이터를 <b>모두 지운다</b> —
 * 피부 리포트·분석 원본(Mongo)·설문 답·비동기 분석 요청·추천 피드백. 얼굴 사진에서 나온 민감 정보라 익명화하지 않고 삭제한다.
 *
 * <h2>🔴 원본(Mongo)은 리포트를 지우기 전에 찾고, Postgres 커밋 전에 지운다</h2>
 * 원본에는 userId 가 없고 리포트의 {@code raw_id} 로만 이어진다. 그리고 Mongo 삭제는 이 트랜잭션(JPA)에 묶이지 않는다.
 * <ul>
 *   <li>Mongo 가 실패하면 → 예외로 이 트랜잭션이 롤백되어 리포트가 남는다 → 재시도 때 같은 raw id 를 다시 찾는다.</li>
 *   <li>Postgres 가 실패하면 → 원본은 이미 지워졌지만 리포트가 남아 재시도가 이어 간다(원본 삭제는 멱등).</li>
 *   <li>🔴 Mongo 삭제를 <b>커밋 뒤로</b> 미루면(별도 트랜잭션·AFTER_COMMIT 리스너) 리포트가 먼저 사라져, Mongo 가 실패한 뒤
 *       raw id 를 찾을 길이 없어 원본이 <b>영영 고아로 남는다.</b> {@code UserDeletedEventRetryTest} 가 이걸 지킨다.</li>
 * </ul>
 *
 * <p>전부 몇 번 실행해도 결과가 같다(멱등) — 이벤트는 최소 1회 오므로 같은 탈퇴가 두 번 와도 안전하다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserDataErasureService {

    private final SkinReportRepository skinReportRepository;
    private final SkinAnalysisRawRepository skinAnalysisRawRepository;
    private final SurveyAnswerRepository surveyAnswerRepository;
    private final SkinAnalysisRequestJpaRepository skinAnalysisRequestRepository;
    private final FeedbackRepository feedbackRepository;

    @Transactional
    public void eraseUserData(long userId) {
        List<String> rawIds = skinReportRepository.findRawIdsByUserId(userId);
        skinAnalysisRawRepository.deleteAllById(rawIds);
        // 그림자 호출(비교용 AILabTools)의 원문은 리포트가 가리키지 않고 요청 id 로만 묶인다 — 요청 id 로 따로 지운다.
        skinAnalysisRawRepository.deleteAllByRequestId(skinAnalysisRequestRepository.findRequestIdsByUserId(userId));
        // 요청 → 리포트 순서(요청이 리포트를 FK 로 가리킨다. cascade 가 있지만 리포트 없는 PENDING 행도 지워야 한다).
        int requests = skinAnalysisRequestRepository.deleteAllByUserId(userId);
        int reports = skinReportRepository.deleteAllByUserId(userId);
        int answers = surveyAnswerRepository.deleteAllByUserId(userId);
        int feedback = feedbackRepository.deleteAllByUserId(userId);
        log.info("탈퇴 회원 데이터 정리: userId={} 분석원본 삭제={} 분석요청 삭제={} 리포트 삭제={} 설문답 삭제={} 피드백 삭제={}",
                userId, rawIds.size(), requests, reports, answers, feedback);
    }
}
