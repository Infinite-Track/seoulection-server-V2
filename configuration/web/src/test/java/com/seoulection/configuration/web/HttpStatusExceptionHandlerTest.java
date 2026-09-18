package com.seoulection.configuration.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 상태코드를 가진 스프링 예외가 catch-all 에 삼켜져 <b>500 으로 새지 않는지</b> 본다(likely-mistakes #32).
 *
 * <p>공통 핸들러에 두므로 이를 상속하는 모든 서비스 advice(identity·notification·product·skin·api-server)가 같은 응답을 낸다.
 * 서비스 advice 에 같은 예외 핸들러를 또 만들면 "Ambiguous @ExceptionHandler" 로 기동이 죽는다(#2) — 여기서만 처리한다.
 */
class HttpStatusExceptionHandlerTest {

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new TestAdvice())
                .build();
    }

    @Test
    @DisplayName("없는 경로(NoResourceFoundException) → 404 RESOURCE_NOT_FOUND")
    void noResource_is404() throws Exception {
        mockMvc.perform(get("/probe/no-resource"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    @DisplayName("ResponseStatusException 404 → RESOURCE_NOT_FOUND, 그 밖 → ACCESS_DENIED(상태는 그대로). 사유 문자열은 나가지 않는다")
    void responseStatus_keepsStatus() throws Exception {
        mockMvc.perform(get("/probe/status").param("code", "404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").value("The requested resource is unavailable."));
        mockMvc.perform(get("/probe/status").param("code", "403"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
    }

    @Test
    @DisplayName("허용하지 않는 메서드 → 405 METHOD_NOT_ALLOWED")
    void wrongMethod_is405() throws Exception {
        mockMvc.perform(post("/probe/get-only"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.error.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("지원하지 않는 Content-Type → 415 UNSUPPORTED_MEDIA_TYPE")
    void wrongContentType_is415() throws Exception {
        mockMvc.perform(post("/probe/json").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.error.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    @DisplayName("필수 쿼리 파라미터·헤더 누락 → 400 INVALID_INPUT")
    void missingParamOrHeader_is400() throws Exception {
        mockMvc.perform(get("/probe/need-param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        mockMvc.perform(get("/probe/need-header"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("그 밖의 예외는 여전히 500 INTERNAL_ERROR — catch-all 은 살아 있다")
    void unexpected_is500() throws Exception {
        mockMvc.perform(get("/probe/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"));
    }

    @RestController
    static class ProbeController {

        @GetMapping("/probe/no-resource")
        void noResource() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/probe/no-resource", "probe/no-resource");
        }

        @GetMapping("/probe/status")
        void status(@RequestParam("code") int code) {
            throw new ResponseStatusException(HttpStatus.valueOf(code), "내부 사유 — 응답에 나가면 안 된다");
        }

        @GetMapping("/probe/get-only")
        String getOnly() {
            return "ok";
        }

        @PostMapping(value = "/probe/json", consumes = MediaType.APPLICATION_JSON_VALUE)
        String json(@RequestBody Map<String, Object> body) {
            return "ok";
        }

        @GetMapping("/probe/need-param")
        String needParam(@RequestParam("q") String q) {
            return q;
        }

        @GetMapping("/probe/need-header")
        String needHeader(@RequestHeader("X-Probe") String h) {
            return h;
        }

        @GetMapping("/probe/boom")
        String boom() {
            throw new IllegalStateException("boom");
        }
    }

    @RestControllerAdvice
    static class TestAdvice extends CommonWebExceptionHandler {
    }
}
