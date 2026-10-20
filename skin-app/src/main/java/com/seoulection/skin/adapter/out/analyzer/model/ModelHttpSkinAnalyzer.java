package com.seoulection.skin.adapter.out.analyzer.model;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.service.ModelReportMapper;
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
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/**
 * 자체 피부 모델의 <b>동기 HTTP API</b> — 광고 유입 비회원 분석({@code skin.guest-analyzer=model})이 쓴다.
 * 회원은 이 경로가 아니라 비동기 요청(S3 + Kafka 워커)으로 간다. 사진은 S3 에 올리지 않고 요청 본문으로만 보낸다.
 *
 * <p><b>호출</b>: {@code POST {SKIN_MODEL_URL}/analyze}, multipart — {@code userId}, {@code front}·{@code left}·{@code right}(셋 다 필수).
 * 모델 서버(seoulection-skin-analysis {@code serving/api.py})가 세 방향을 모두 요구하므로 비회원도 3장을 보내야 한다.
 * 비회원이라 {@code userId} 에는 개인정보가 아닌 매 호출 새 UUID 를 보낸다.
 *
 * <p><b>응답</b>: 늘 HTTP 200 이고, 완료 이벤트({@code skin.analysis.completed.v1}, 계약 0.7.0)와 같은 본문이다 — 모델 서버가 Kafka 워커와
 * 같은 함수로 만든다. 그래서 {@link AnalysisCompletedV1} 로 읽어 회원 경로와 같은 {@link ModelReportMapper} 로 바꾼다.
 * 실패는 HTTP 상태가 아니라 {@code status: FAILED} + {@code failureReason} 으로 온다.
 * 등급 → 점수는 회원과 같은 규칙이다. 피부 타입은 모델이 주지 않는다(설문에서 온다).
 *
 * <p><b>에러</b>: 본문의 {@code failureReason} — NO_FACE 는 얼굴 미검출, LOW_QUALITY·INVALID_REQUEST 는 사진 문제, MODEL_ERROR 는 모델 서버 문제.
 * HTTP 400·422(필수 필드 누락 등)는 사진 문제, 그 밖의 상태·연결 실패·해석 실패는 모델 서버 쪽 문제(503).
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
        if (images.left() == null || images.right() == null) {
            // 컨트롤러가 먼저 막는다. 여기까지 오면 호출 쪽 버그 — 모델 서버는 어차피 422 로 거절한다.
            throw new SkinAnalysisException(Reason.BAD_IMAGE, "자체 모델은 정면·왼쪽·오른쪽 3장이 모두 필요하다.");
        }
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        body.part("userId", UUID.randomUUID().toString());
        addJpeg(body, "front", images.front());
        addJpeg(body, "left", images.left());
        addJpeg(body, "right", images.right());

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

        AnalysisCompletedV1 result;
        try {
            result = objectMapper.readValue(rawJson, AnalysisCompletedV1.class);
        } catch (RuntimeException e) {
            throw new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE, "모델 서버 응답 해석 실패: " + e.getMessage(), e);
        }
        if (result.status() != AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED) {
            throw forFailure(result);
        }
        try {
            Instant analyzedAt = Instant.now();
            var categories = mapper.toCategories(result);
            SkinCategoryReport report = new SkinCategoryReport(null, categories, analyzedAt);
            return new SkinAnalysisResult(report, PhotoAnalysisProvider.MODEL.code(), analyzedAt,
                    org.bson.Document.parse(rawJson));
        } catch (RuntimeException e) {
            throw new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE, "모델 서버 응답 해석 실패: " + e.getMessage(), e);
        }
    }

    /** 모델 서버가 본문으로 알린 실패 → 사용자가 고칠 수 있는 사진 문제인지, 서버 문제인지. */
    static SkinAnalysisException forFailure(AnalysisCompletedV1 result) {
        var failure = result.failureReason();
        Reason reason = failure == null ? Reason.ANALYZER_UNAVAILABLE : switch (failure) {
            case NO_FACE -> Reason.NO_FACE;
            case LOW_QUALITY, INVALID_REQUEST -> Reason.BAD_IMAGE;
            case MODEL_ERROR -> Reason.ANALYZER_UNAVAILABLE;
        };
        return new SkinAnalysisException(reason, "모델 분석 실패: " + failure + " (" + result.failureDetail() + ")", null);
    }

    static SkinAnalysisException forHttpStatus(int status, String responseBody, Throwable cause) {
        Reason reason = Reason.ANALYZER_UNAVAILABLE;
        if (status == 400 || status == 422) {
            boolean face = responseBody != null && responseBody.toLowerCase(Locale.ROOT).contains("face");
            reason = face ? Reason.NO_FACE : Reason.BAD_IMAGE;
        }
        return new SkinAnalysisException(reason, "모델 서버 HTTP " + status + " 응답: " + snippet(responseBody), cause);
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
