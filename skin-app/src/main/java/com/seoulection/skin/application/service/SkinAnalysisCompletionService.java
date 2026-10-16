package com.seoulection.skin.application.service;

import com.seoulection.contract.skin.AnalysisCompletedV1;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaEntity;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.port.out.SkinReportRepository;
import com.seoulection.skin.domain.vo.ModelAnalysisResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/**
 * 모델 워커의 완료 이벤트({@code skin.analysis.completed.v1})를 저장한다 — 요청 상태와 리포트의 모델 결과를 <b>한 트랜잭션</b>에.
 *
 * <p>요청 행은 상태·본문을 갱신하고, 성공이면 요청이 가리키는 {@code skin_report} 의 model_* 컬럼을 채운다.
 * 실패({@code FAILED})는 요청 상태만 바꾼다 — 리포트에는 AILabTools 결과가 이미 있으므로 사용자가 보는 프로필은 그대로다.
 *
 * <p>모르는 requestId 는 예외다. 요청 행은 발행 전에 커밋되므로(요청 서비스) 정상 경로에서는 생길 수 없고,
 * 생겼다면 테스트 메시지나 탈퇴로 지워진 요청이다. 예외로 올려 기본 팩토리가 컨테이너를 멈추게 둔다(조용히 버리지 않는다).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SkinAnalysisCompletionService {

    private final SkinAnalysisRequestJpaRepository requests;
    private final SkinReportRepository reports;
    private final ObjectMapper objectMapper;

    /** @return 갱신된 요청(SSE 로 보낼 소유자 확인용). */
    @Transactional
    public SkinAnalysisRequestJpaEntity complete(AnalysisCompletedV1 event, String payload) {
        var request = requests.findById(event.requestId())
                .orElseThrow(() -> new IllegalStateException(
                        "Unknown skin analysis request: " + event.requestId()));
        request.complete(event.status().name(), payload, event.occurredAt());
        requests.save(request);

        if (event.status() == AnalysisCompletedV1.AnalysisCompletedV1Status.SUCCEEDED) {
            if (request.getReportId() == null) {
                // V14 이전에 만들어진 요청(리포트 없이 발행된 것). 결과는 요청 행의 payload 에만 남는다.
                log.warn("리포트가 연결되지 않은 요청에 모델 결과가 왔다 — 요청 행에만 보관: requestId={}", event.requestId());
            } else {
                reports.attachModelResult(request.getReportId(), toModelResult(event));
            }
        }
        return request;
    }

    @SuppressWarnings("unchecked")
    private ModelAnalysisResult toModelResult(AnalysisCompletedV1 event) {
        // 계약 DTO(중첩 레코드)를 jsonb 에 넣을 Map 으로. 필드 이름은 계약 스키마의 이름 그대로 남는다.
        Map<String, Double> regionScores = event.regionScores() == null ? null
                : objectMapper.convertValue(event.regionScores(), Map.class);
        Map<String, Object> metrics = event.metrics() == null ? null
                : objectMapper.convertValue(event.metrics(), Map.class);
        return new ModelAnalysisResult(event.totalScore(), regionScores, metrics,
                event.skinAge(), event.modelVersion(), event.occurredAt());
    }
}
