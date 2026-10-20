package com.seoulection.skin.adapter.out.analyzer.ailabtools;

import com.seoulection.skin.application.port.out.SkinAnalyzer;
import com.seoulection.skin.application.dto.command.SkinImageSet;
import com.seoulection.skin.application.dto.result.SkinAnalysisResult;
import com.seoulection.skin.domain.enums.PhotoAnalysisProvider;
import com.seoulection.skin.application.dto.result.SkinCategoryReport;
import com.seoulection.skin.domain.exception.SkinAnalysisException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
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

/**
 * AILabTools "Skin Analyze Pro" 실연동 분석기.
 *
 * <p>활성화: 주 분석기({@code skin.analyzer=ailabtools}) 또는 그림자 분석기({@code skin.shadow-analyzer=ailabtools})로
 * 지정됐을 때만 빈으로 등록된다 — {@code SkinAnalyzerConfiguration}. 기본값은 {@code mock} 이라 API 키 없이도 앱이 뜬다.
 *
 * <p>요청 스펙(문서 v1.6.2): {@code POST https://www.ailabapi.com/.../skin-analysis-pro},
 * 헤더 {@code ailabapi-api-key}, multipart 필드 {@code image}(JPG, ≤8MB).
 *
 * <p><b>측면 사진:</b> 묶음에 좌·우가 있으면 {@code left_side_image}/{@code right_side_image}로 같이 보낸다
 * (문서 권장 yaw 45°). 측면 결과는 {@code left_side_result}/{@code right_side_result}로 <b>따로</b> 오고
 * 8카테고리 점수({@code result})는 정면 기준 그대로라 매퍼는 바뀌지 않는다.
 * 턱선 결과({@code return_side_results=jawline_info})도 요청해 원본에 남긴다 — 자체 모델 비교용.
 *
 * <p>⚠️ 문서가 "left"의 기준(사용자 기준 왼쪽 얼굴인지, 화면 기준인지)을 밝히지 않는다. 지금은 우리 정의
 * ({@link SkinImageSet#left()} = 사용자 기준 왼쪽 얼굴)를 그대로 {@code left_side_image}로 보낸다.
 * 실호출에서 {@code left_jawline_mark}가 반대쪽을 가리키면 아래 두 파트의 좌우만 바꾼다.
 */
@Service
@ConditionalOnExpression("'${skin.analyzer:mock}' == 'ailabtools' or '${skin.shadow-analyzer:none}' == 'ailabtools'"
        + " or '${skin.guest-analyzer:mock}' == 'ailabtools'")
public class AiLabToolsSkinAnalyzer implements SkinAnalyzer {

    // 외부 분석기가 멈춰도 요청 스레드를 무한 점유하지 않도록 타임아웃을 건다.
    // 초과 시 RestClientException으로 떨어져 아래 catch가 ANALYZER_UNAVAILABLE(503)로 변환한다.
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    // 이미지 분석이라 넉넉히. 측면 포함 3장이면 업로드·분석이 길어져 45초로 잡았다(실측 전 추정 — 운영 지연을 보고 조정).
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(45);

    private final RestClient restClient;
    private final AiLabToolsReportMapper mapper;
    private final ObjectMapper objectMapper;
    private final String endpoint;
    private final String apiKey;

    public AiLabToolsSkinAnalyzer(AiLabToolsReportMapper mapper,
                                  ObjectMapper objectMapper,
                                  @Value("${ailabtools.base-url}") String endpoint,
                                  @Value("${ailabtools.api-key}") String apiKey) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(factory).build();
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.endpoint = endpoint;
        this.apiKey = apiKey;
    }

    @Override
    public SkinAnalysisResult analyze(SkinImageSet images) {
        MultipartBodyBuilder body = new MultipartBodyBuilder();
        addJpeg(body, "image", images.front(), "selfie.jpg");
        if (images.hasSides()) {
            addJpeg(body, "left_side_image", images.left(), "left.jpg");
            addJpeg(body, "right_side_image", images.right(), "right.jpg");
            body.part("return_side_results", "jawline_info");
        }

        String rawJson;
        try {
            // 원본을 무손실로 보관하려고 DTO가 아니라 원본 JSON 문자열로 받는다.
            // (DTO는 @JsonIgnoreProperties로 모르는 필드를 버려서 원본 보존이 깨짐)
            rawJson = restClient.post()
                    .uri(endpoint)
                    .header("ailabapi-api-key", apiKey)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body.build())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            // AILabTools가 4xx/5xx로 응답 → 상태코드로 원인 분류(키/쿼터 vs 장애)
            throw AiLabToolsErrors.forHttpStatus(
                    e.getStatusCode().value(), e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            // 연결 실패 등 HTTP 응답 자체를 못 받음
            throw AiLabToolsErrors.forNetworkFailure(e);
        }

        if (rawJson == null || rawJson.isBlank()) {
            throw AiLabToolsErrors.forResponseBody(null);
        }

        try {
            // 같은 원본을 두 갈래로: (1) 8카테고리 가공용 타입 DTO, (2) 보관용 무손실 Document.
            AiLabToolsResponse response = objectMapper.readValue(rawJson, AiLabToolsResponse.class);
            if (response.errorCode() != 0 || response.result() == null) {
                // HTTP 200인데 본문이 실패 → 이미지 내용 문제(사용자가 고칠 수 있음)
                throw AiLabToolsErrors.forResponseBody(response);
            }

            Instant analyzedAt = Instant.now();
            SkinCategoryReport report = mapper.toReport(response, analyzedAt);
            org.bson.Document raw = org.bson.Document.parse(rawJson);
            return new SkinAnalysisResult(report, PhotoAnalysisProvider.AILABTOOLS.code(), analyzedAt, raw);
        } catch (SkinAnalysisException e) {
            throw e; // 의도된 분류(NO_FACE/BAD_IMAGE)는 그대로 전파
        } catch (RuntimeException e) {
            // 비-JSON/누락 필드(NPE)/미지 skin_type 코드 등 구조 이상 → 우리가 다룰 수 없는 업스트림 이상.
            // (원인이 사용자 이미지가 아니라 응답 형식이므로 400이 아니라 503으로 본다.)
            throw AiLabToolsErrors.forResponseParseFailure(e);
        }
    }

    private static void addJpeg(MultipartBodyBuilder body, String name, byte[] data, String filename) {
        body.part(name, new ByteArrayResource(data) {
            @Override
            public String getFilename() {
                return filename; // AILabTools가 파일 파트로 인식하도록 파일명 필요
            }
        }).contentType(MediaType.IMAGE_JPEG);
    }
}
