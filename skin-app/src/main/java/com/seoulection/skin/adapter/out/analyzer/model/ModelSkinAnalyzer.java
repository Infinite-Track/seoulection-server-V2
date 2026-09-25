package com.seoulection.skin.adapter.out.analyzer.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.enums.SkinCategory;
import com.seoulection.skin.domain.enums.SkinType;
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
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/**
 * 자체 피부 분석 모델 서버 연동 분석기.
 *
 * <p>활성화: {@code skin.analyzer=model}(환경변수 {@code SKIN_ANALYZER=model}) 일 때만 빈으로 등록된다.
 * 모델 서버 주소는 {@code SKIN_MODEL_URL}. 비어 있으면 <b>기동을 실패</b>시킨다 — 설정이 빠진 채 떠서
 * 분석 요청마다 503을 내는 것보다 배포 시점에 드러나는 편이 낫다.
 *
 * <p><b>호출 계약</b>(모델 서버가 지켜야 하는 형식 — 바꾸면 이 클래스와 모델 서버를 같이 바꾼다):
 * <ul>
 *   <li>요청: {@code POST {SKIN_MODEL_URL}/v1/analyze}, multipart JPEG —
 *       {@code front}(필수), {@code left}/{@code right}(사용자 기준 좌·우 측면, 둘 다 있거나 둘 다 없음)</li>
 *   <li>성공 200: {@code {"model_version": "...", "skin_type": "dry|oily|combination|normal|sensitive",
 *       "scores": {"water_score": 0.72, ...}}} — 점수 키는 {@link SkinCategory#key()} 10개 전부,
 *       값은 0.0~1.0이며 <b>높을수록 건강</b>(기존 리포트와 같은 방향)</li>
 *   <li>실패 422: {@code {"error": {"code": "NO_FACE" | "BAD_IMAGE", "message": "..."}}} — 사용자가 고칠 수 있는 사진 문제</li>
 *   <li>그 밖의 상태·연결 실패·형식 위반 → 모델 서버 쪽 문제로 보고 {@link Reason#ANALYZER_UNAVAILABLE}(503)</li>
 * </ul>
 *
 * <p>AILabTools와 달리 에러 형식을 우리가 정했으므로 문자열 휴리스틱이 아니라 {@code error.code}로 정확히 분류한다.
 * 원본 JSON은 통째로 보관한다({@code model_version} 포함 — 모델 버전별 결과 비교용).
 */
@Service
@ConditionalOnProperty(name = "skin.analyzer", havingValue = "model")
public class ModelSkinAnalyzer implements SkinAnalyzer {

    static final String PROVIDER = "model";
    private static final String ANALYZE_PATH = "/v1/analyze";

    // AILabTools와 같은 기준 — 연결은 짧게, 읽기는 3장 분석을 담을 만큼 넉넉히.
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(45);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String endpoint;

    public ModelSkinAnalyzer(ObjectMapper objectMapper,
                             @Value("${skin.model.base-url}") String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalStateException(
                    "skin.analyzer=model 인데 SKIN_MODEL_URL(skin.model.base-url)이 비어 있다.");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.objectMapper = objectMapper;
        this.endpoint = stripTrailingSlash(baseUrl.strip()) + ANALYZE_PATH;
    }

    @Override
    public SkinAnalysisResult analyze(SkinImageSet images) {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        addJpeg(body, "front", images.front(), "front.jpg");
        if (images.hasSides()) {
            addJpeg(body, "left", images.left(), "left.jpg");
            addJpeg(body, "right", images.right(), "right.jpg");
        }

        String rawJson;
        try {
            // 원본 무손실 보관을 위해 DTO가 아니라 문자열로 받는다(AiLabToolsSkinAnalyzer와 같은 이유).
            rawJson = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body.build())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw forHttpStatus(e.getStatusCode().value(), e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            throw new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE,
                    "모델 서버 연결 실패: " + e.getMessage(), e);
        }

        try {
            ModelResponse response = objectMapper.readValue(rawJson, ModelResponse.class);
            Instant analyzedAt = Instant.now();
            SkinCategoryReport report = SkinCategoryReport.of(
                    toSkinType(response.skinType()), toScores(response.scores()), analyzedAt);
            org.bson.Document raw = org.bson.Document.parse(rawJson);
            return new SkinAnalysisResult(report, PROVIDER, analyzedAt, raw);
        } catch (RuntimeException e) {
            // 비-JSON/빈 본문/점수 누락·범위 밖/모르는 skin_type — 사용자 사진이 아니라 계약 위반이다.
            throw new SkinAnalysisException(Reason.ANALYZER_UNAVAILABLE,
                    "모델 서버 응답 해석 실패: " + e.getMessage(), e);
        }
    }

    /** 422만 사용자 사진 문제로 본다. 나머지 4xx는 우리가 계약을 어긴 요청이라 서버 측 문제다. */
    SkinAnalysisException forHttpStatus(int status, String responseBody, Throwable cause) {
        Reason reason = Reason.ANALYZER_UNAVAILABLE;
        if (status == 422) {
            String code = errorCodeOf(responseBody);
            reason = "NO_FACE".equals(code) ? Reason.NO_FACE : Reason.BAD_IMAGE;
        }
        return new SkinAnalysisException(reason,
                "모델 서버 HTTP " + status + " 응답: " + snippet(responseBody), cause);
    }

    /** 에러 본문에서 {@code error.code}를 꺼낸다. 형식이 깨져 있으면 {@code null} — 분류 자체가 무너지지 않게 삼킨다. */
    private String errorCodeOf(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return null;
        }
        try {
            ErrorBody body = objectMapper.readValue(responseBody, ErrorBody.class);
            return body.error() == null ? null : body.error().code();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static SkinType toSkinType(String code) {
        return Arrays.stream(SkinType.values())
                .filter(t -> t.code().equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("모르는 skin_type: " + code));
    }

    private static Map<SkinCategory, Double> toScores(Map<String, Double> raw) {
        if (raw == null) {
            throw new IllegalArgumentException("scores 누락");
        }
        Map<SkinCategory, Double> scores = new EnumMap<>(SkinCategory.class);
        for (SkinCategory category : SkinCategory.values()) {
            Double value = raw.get(category.key());
            if (value == null || value < 0.0 || value > 1.0) {
                throw new IllegalArgumentException(category.key() + " 점수가 없거나 0~1 밖: " + value);
            }
            scores.put(category, value);
        }
        return scores;
    }

    private static void addJpeg(MultipartBodyBuilder body, String name, byte[] data, String filename) {
        body.part(name, new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return filename; // 파일 파트로 인식되도록 파일명 필요
            }
        }).contentType(MediaType.IMAGE_JPEG);
    }

    private static String stripTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String snippet(String body) {
        if (body == null || body.isBlank()) {
            return "(empty)";
        }
        String trimmed = body.strip();
        return trimmed.length() <= 300 ? trimmed : trimmed.substring(0, 300) + "...";
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ModelResponse(
            @JsonProperty("model_version") String modelVersion,
            @JsonProperty("skin_type") String skinType,
            @JsonProperty("scores") Map<String, Double> scores
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ErrorBody(@JsonProperty("error") Error error) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Error(@JsonProperty("code") String code, @JsonProperty("message") String message) {
        }
    }
}
