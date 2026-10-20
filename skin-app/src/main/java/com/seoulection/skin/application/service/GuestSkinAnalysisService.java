package com.seoulection.skin.application.service;

import com.seoulection.feedback.application.port.out.FeedbackRepository;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.GuestSkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisReportResult;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryResult;
import com.seoulection.skin.application.port.out.GuestAnalysisClaimRegistry;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.entity.SkinReport;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.exception.GuestAnalysisAlreadyClaimedException;
import com.seoulection.skin.domain.vo.CategoryScore;
import com.seoulection.skin.domain.vo.TopConcerns;
import com.seoulection.survey.application.dto.result.SurveyDerivedInput;
import com.seoulection.survey.application.service.SurveyFeatureResolver;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 광고 유입 비회원의 일회성 사진 분석과, 로그인 뒤 그 결과를 회원 리포트로 저장(claim)하는 유스케이스.
 *
 * <p><b>분석</b>: 비회원 분석기({@code skin.guest-analyzer}, 운영은 자체 모델의 동기 HTTP)를 부르고 <b>아무것도 저장하지 않는다</b> —
 * S3·Mongo·Postgres·Kafka 모두 안 쓴다. 사진 지표는 그 분석기가 믿는 지표만 남기고({@link PhotoAnalysisProvider}),
 * 회원 화면과 같은 규칙으로 등급을 매겨 돌려준다. 저장용 티켓({@link GuestAnalysisClaimCodec})을 함께 준다.
 *
 * <p><b>저장(claim)</b>: 티켓을 검증하고 1회 사용 처리한 뒤 리포트를 만들고(원문이 없으니 {@code raw_id} 는 null),
 * 비회원일 때 같은 분석 id 로 보낸 피드백을 이 회원·리포트에 잇는다.
 * 피부 타입은 분석기가 준 값, 없으면(자체 모델) 회원 설문의 값 — 비동기 모델 경로({@link SkinAnalysisCompletionService})와 같다.
 * ⚠️ 사용 기록을 저장보다 먼저 남긴다. 저장이 실패하면 그 티켓은 다시 못 쓴다(다시 분석해야 한다) — 중복 리포트보다 낫다.
 */
@Service
public class GuestSkinAnalysisService {

    private final SkinAnalyzer guestAnalyzer;
    private final SkinScoreCombiner skinScoreCombiner;
    private final GuestAnalysisClaimCodec claimCodec;
    private final GuestAnalysisClaimRegistry claimRegistry;
    private final SkinReportRepository skinReportRepository;
    private final SurveyFeatureResolver surveyFeatureResolver;
    private final FeedbackRepository feedbackRepository;

    public GuestSkinAnalysisService(@Qualifier(SkinAnalyzerConfiguration.GUEST_ANALYZER) SkinAnalyzer guestAnalyzer,
                                    SkinScoreCombiner skinScoreCombiner,
                                    GuestAnalysisClaimCodec claimCodec,
                                    GuestAnalysisClaimRegistry claimRegistry,
                                    SkinReportRepository skinReportRepository,
                                    SurveyFeatureResolver surveyFeatureResolver,
                                    FeedbackRepository feedbackRepository) {
        this.guestAnalyzer = guestAnalyzer;
        this.skinScoreCombiner = skinScoreCombiner;
        this.claimCodec = claimCodec;
        this.claimRegistry = claimRegistry;
        this.skinReportRepository = skinReportRepository;
        this.surveyFeatureResolver = surveyFeatureResolver;
        this.feedbackRepository = feedbackRepository;
    }

    public GuestSkinAnalysisResult analyze(SkinImageSet images) {
        SkinAnalysisResult result = guestAnalyzer.analyze(images);
        List<CategoryScore> photo = trustedOnly(result.provider(), result.report().categories());
        List<CategoryScore> combined = skinScoreCombiner.combine(photo, SurveyDerivedInput.of(List.of(), List.of()));

        String analysisId = UUID.randomUUID().toString();
        var skinType = result.report().skinType();
        String token = claimCodec.issue(analysisId, result.provider(), modelVersionOf(result.rawResponse()),
                result.report().skinTypeCode(), photo, result.analyzedAt());
        return new GuestSkinAnalysisResult(
                null,
                skinType == null ? null : skinType.displayName(),
                result.report().skinTypeCode(),
                combined.stream().map(SkinCategoryResult::from).toList(),
                TopConcerns.of(combined),
                result.analyzedAt(),
                photo.stream().map(CategoryScore::key).toList(),
                token,
                analysisId);
    }

    @Transactional
    public SkinAnalysisReportResult claim(String claimToken, Long userId) {
        GuestAnalysisClaimCodec.Claim claim = claimCodec.verify(claimToken);
        if (!claimRegistry.markUsed(claim.analysisId(), claim.expiresAt())) {
            throw new GuestAnalysisAlreadyClaimedException(claim.analysisId());
        }
        SurveyDerivedInput survey = surveyFeatureResolver.resolve(userId);
        String skinTypeCode = claim.skinTypeCode() != null
                ? SkinAnalysisCompletionService.knownSkinTypeCode(claim.skinTypeCode())
                : SkinAnalysisCompletionService.knownSkinTypeCode(survey.skinTypeCode());
        SkinReport saved = skinReportRepository.save(SkinReport.of(
                userId, null, claim.provider(), claim.modelVersion(), skinTypeCode,
                trustedOnly(claim.provider(), claim.categories()), claim.analyzedAt(), null));
        // 비회원일 때 보낸 피드백을 이 회원·리포트에 잇는다 — 로그인 뒤 같은 사람에게 다시 묻지 않게.
        feedbackRepository.attachGuestFeedback(claim.analysisId(), userId, saved.id());
        return SkinAnalysisReportResult.from(saved, skinScoreCombiner.combine(saved.categories(), survey));
    }

    /** 분석기가 믿는 지표만, 등급 판정 없이(저장·병합 전 원본 값). */
    private static List<CategoryScore> trustedOnly(String provider, List<CategoryScore> categories) {
        Set<String> trusted = Set.copyOf(PhotoAnalysisProvider.trustedAmong(
                provider, categories.stream().map(CategoryScore::key).toList()));
        return categories.stream()
                .filter(c -> trusted.contains(c.key()))
                .map(c -> new CategoryScore(c.key(), c.score()))
                .toList();
    }

    /** 자체 모델 응답의 {@code model_version}. 없거나 원문이 없으면(Mock) null. */
    static String modelVersionOf(org.bson.Document raw) {
        if (raw == null) {
            return null;
        }
        Object version = raw.get("model_version") != null ? raw.get("model_version") : raw.get("modelVersion");
        return version == null ? null : version.toString();
    }
}
