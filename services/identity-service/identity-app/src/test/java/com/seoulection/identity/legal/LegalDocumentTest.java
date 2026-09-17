package com.seoulection.identity.legal;

import com.seoulection.identity.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 법적 문서 조회가 <b>실제로 열리는지</b> 본다.
 *
 * <p>🔴 <b>이 테스트가 없어서 두 가지가 동시에 깨진 채 넘어갔다</b>(2026-09-03, 스택을 띄워서야 드러났다):
 * <ol>
 *   <li>컨트롤러가 {@code java-library} 모듈로 옮겨가면서 <b>{@code -parameters} 를 못 받아</b>
 *       {@code @PathVariable} 이 이름을 찾지 못했다. 엔드포인트가 통째로 400 이었다.</li>
 *   <li>컨트롤러는 옮겼는데 <b>마크다운 리소스는 api-server 에 남아</b> 클래스패스에 없었다.</li>
 * </ol>
 * 둘 다 <b>컴파일·기동·슬라이스 테스트를 전부 통과</b>한다. 실제 요청만이 잡는다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LegalDocumentTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    @DisplayName("문서 키가 경로 변수로 바인딩되고, 그 문서가 클래스패스에서 실제로 읽힌다")
    void documentIsBoundAndLoaded() throws Exception {
        mockMvc.perform(get("/api/v1/legal/ai-analysis"))
                .andExpect(status().isOk())
                // 키가 바인딩됐다는 증거 — 안 되면 400 INVALID_INPUT 이다.
                .andExpect(jsonPath("$.key").value("ai-analysis"))
                // 리소스가 이 모듈의 클래스패스에 있다는 증거 — 없으면 500 이다.
                .andExpect(jsonPath("$.content").isNotEmpty());
    }

    @Test
    @DisplayName("모르는 문서 키는 404 RESOURCE_NOT_FOUND 다 — 500 으로 새지 않는다")
    void unknownDocumentIs404() throws Exception {
        // 컨트롤러는 404(ResponseStatusException)를 던진다. 예전에는 공통 catch-all 이 삼켜 500 이었고,
        // 분리(006) 중에는 기준 응답(baseline/index.tsv public_legal_terms=500)을 지키려고 500 을 고정했었다.
        // 2026-09-17 응답 변경을 별도 결정으로 내려 IdentityExceptionAdvice 가 잡게 했다(likely-mistakes #32).
        mockMvc.perform(get("/api/v1/legal/TERMS_OF_SERVICE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }
}
