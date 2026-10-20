package com.seoulection.skin.adapter.out.analyzer.model;

import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.service.ModelReportMapper;
import com.seoulection.skin.application.service.ModelReportMapper.Grade;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import com.seoulection.skin.domain.exception.SkinAnalysisException.Reason;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * 자체 피부 모델의 <b>동기 HTTP API</b> — 광고 유입 비회원 분석({@code skin.guest-analyzer=model})이 쓴다.
 * 회원은 이 경로가 아니라 비동기 요청(S3 + Kafka 워커)으로 간다. 사진은 S3 에 올리지 않고 요청 본문으로만 보낸다.
 *
 * <p><b>호출</b>: {@code POST {SKIN_MODEL_URL}/analyze}, multipart — {@code user_id}, {@code front}(필수), {@code left}/{@code right}(선택).
 * 비회원이라 {@code user_id} 에는 개인정보가 아닌 매 호출 새 UUID 를 보낸다.
 *
 * <p><b>응답</b>: ⚠️ 2026-10-21 기준 실제 응답 샘플을 아직 받지 못했다(모델 서버는 EKS 에서만 열려 있다). 그래서 두 모양을 다 읽는다 —
 * 완료 이벤트와 같은 {@code totalScore.{poreGrade,wrinkleGrade,pigmentGrade}} 또는 모델 원래 출력의
 * {@code pore_grade}·{@code wrinkle_grade}·{@code pigment_grade}(각 {@code {grade, expected}}). {@code model_version} 이 있으면 꼬리표로 쓴다.
 * 샘플을 받으면 실제 모양 하나로 줄이고 테스트 픽스처로 남길 것.
 * 등급 → 점수는 완료 이벤트와 같은 {@link ModelReportMapper} 규칙이다. 피부 타입은 모델이 주지 않는다(설문에서 온다).
 *
 * <p><b>에러</b>: 400·422 는 사진 문제(본문에 "face" 가 있으면 얼굴 미검출), 그 밖의 상태·연결 실패·해석 실패는 모델 서버 쪽 문제(503).
 */
@Service
@ConditionalOnProperty(name = "skin.guest-analyzer", havingValue = "model")
public class ModelHttpSkinAnalyzer implements SkinAnalyzer {

    private static final String ANALYZE_PATH = "/analyze";
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    // 3장 추론을 담을 만큼. 실측 전 추정 — 운영 지연을 보고 조정.
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(45);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final ModelReportMapper mapper;
    private final String endpoint;

    public ModelHttpSkinAnalyzer(ObjectMapper objectMapper, ModelReportMapper mapper,
                                 @Value("${skin.model.base-url:}") String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException("skin.guest-analyzer=model 인데 SKIN_MODEL_URL(skin.model.base-url)이 비어 있다.");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.objectMapper = objectMapper;
        this.mapper = mapper;
        String base = baseUrl.strip();
        this.endpoint = (base.endsWith("/") ? base.substring(0, base.length() - 1) : base) + ANALYZE_PATH;
    }

    @Override
    public SkinAnalysisResult analyze(SkinImageSet images) {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("user_id", UUID.randomUUID().toString());
        addJpeg(body, "front", images.front());
        if (images.left() != null) {
            addJpeg(body, "left", images.left());
        }
        if (images.right() != null) {
            addJpeg(body, "right", images.right());
        }

        String rawJson;
        try {
            rawJson = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body.build())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw forHttpStatus(e.getStatusCode().value(), e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            throw new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE, "모델 서버 연결 실패: " + e.getMessage(), e);
        }

        try {
            JsonNode root = objectMapper.readTree(rawJson);
            Instant analyzedAt = Instant.now();
            var categories = mapper.toCategories("guest-http",
                    grade(root, "poreGrade", "pore_grade"),
                    grade(root, "wrinkleGrade", "wrinkle_grade"),
                    grade(root, "pigmentGrade", "pigment_grade"));
            SkinCategoryReport report = new SkinCategoryReport(null, categories, analyzedAt);
            return new SkinAnalysisResult(report, PhotoAnalysisProvider.MODEL.code(), analyzedAt,
                    org.bson.Document.parse(rawJson));
        } catch (RuntimeException e) {
            throw new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE, "모델 서버 응답 해석 실패: " + e.getMessage(), e);
        }
    }

    static SkinAnalysisException forHttpStatus(int status, String responseBody, Throwable cause) {
        Reason reason = Reason.ANALYZER_UNAVAILABLE;
        if (status == 400 || status == 422) {
            boolean face = responseBody != null && responseBody.toLowerCase(Locale.ROOT).contains("face");
            reason = face ? Reason.NO_FACE : Reason.BAD_IMAGE;
        }
        return new SkinAnalysisException(reason, "모델 서버 HTTP " + status + " 응답: " + snippet(responseBody), cause);
    }

    /** {@code totalScore.<camel>} 이 있으면 그걸, 없으면 최상위 {@code <snake>}. */
    private static Grade grade(JsonNode root, String camel, String snake) {
        JsonNode node = root.path("totalScore").path(camel);
        if (node.isMissingNode() || node.isNull()) {
            node = root.path(snake);
        }
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        JsonNode grade = node.path("grade");
        JsonNode expected = node.path("expected");
        return new Grade(grade.isValueNode() && !grade.isNull() ? grade.asString() : null,
                expected.isNumber() ? expected.asDouble() : null);
    }

    private static void addJpeg(MultipartBodyBuilder body, String name, byte[] bytes) {
        body.part(name, new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return name + ".jpg"; // 파일 파트로 인식되도록 파일명이 필요하다
            }
        }).contentType(MediaType.IMAGE_JPEG);
    }

    private static String snippet(String body) {
        if (body == null || body.isBlank()) {
            return "(empty)";
        }
        return body.length() <= 300 ? body : body.substring(0, 300) + "…";
    }
}
