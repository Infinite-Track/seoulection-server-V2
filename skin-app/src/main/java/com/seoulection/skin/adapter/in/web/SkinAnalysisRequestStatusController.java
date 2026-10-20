package com.seoulection.skin.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.skin.adapter.out.persistence.jpa.SkinAnalysisRequestJpaRepository;
import com.seoulection.skin.application.dto.result.SkinAnalysisRequestResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.http.HttpStatus.NOT_FOUND;

/**
 * 비동기 분석 요청의 상태 조회 — 프론트가 결과가 나올 때까지 몇 초 간격으로 부른다(폴링).
 *
 * <p><b>왜 SSE 가 아니라 폴링인가(2026-10-21):</b> 결과는 한 번뿐이고 분석은 하루 횟수 제한이 있어 드물다. SSE 는 연결이
 * 접속한 포드 메모리에 묶여 포드 간 알림(방송)이 따로 필요했고, 게이트웨이가 첫 바이트 전까지 헤더를 넘기지 않거나
 * 로드밸런서가 조용한 연결을 끊는 등 긴 연결에서만 생기는 문제가 이어졌다. 폴링은 어느 포드든 DB 만 읽으면 된다.
 *
 * <p>본문은 202 응답과 같은 {@link SkinAnalysisRequestResult} 형태다. 끝난 요청은 완료 때 저장해 둔 본문을 그대로 돌려준다.
 */
@RestController
@RequestMapping("/api/v1/skin/analysis-requests")
@RequiredArgsConstructor
public class SkinAnalysisRequestStatusController {

    private final SkinAnalysisRequestJpaRepository requests;
    private final ObjectMapper objectMapper;

    @GetMapping("/{requestId}")
    public ResponseEntity<String> status(@PathVariable String requestId,
                                         @AuthenticationPrincipal AuthenticatedUser user) {
        // 남의 요청은 있어도 없는 것과 같이 404 — 요청 id 가 있는지조차 알려주지 않는다.
        var request = requests.findByRequestIdAndUserId(requestId, user.userId())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        String body = request.isPending() || request.getResultPayload() == null
                ? objectMapper.writeValueAsString(SkinAnalysisRequestResult.pending(requestId))
                : request.getResultPayload();
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
