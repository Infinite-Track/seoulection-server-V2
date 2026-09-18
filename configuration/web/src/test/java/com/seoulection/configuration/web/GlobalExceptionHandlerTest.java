package com.seoulection.configuration.web;

import com.seoulection.common.exception.DomainException;
import com.seoulection.common.exception.ErrorStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerTest {
    private MockMvc mvc;
    private RuntimeException failure;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new TestCommonWebExceptionHandler()).build();
    }

    @ParameterizedTest
    @CsvSource({"BAD_REQUEST,400", "UNAUTHORIZED,401", "FORBIDDEN,403", "NOT_FOUND,404",
            "CONFLICT,409", "UNAVAILABLE,503", "INTERNAL,500"})
    void mapsDomainStatusWithoutExposingInternalDetail(ErrorStatus errorStatus, int status) throws Exception {
        failure = new DomainException("private database detail") {
            public String code() { return "DOMAIN_FAILURE"; }
            public String userMessage() { return "Public message"; }
            public ErrorStatus errorStatus() { return errorStatus; }
        };
        mvc.perform(get("/failure")).andExpect(status().is(status))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("DOMAIN_FAILURE"))
                .andExpect(jsonPath("$.error.message").value("Public message"));
    }

    @Test
    void timeoutReturnsUnavailable() throws Exception {
        failure = new QueryTimeoutException("private database detail");
        mvc.perform(get("/failure")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.error.message").value("Something went wrong. Please try again shortly."));
    }

    @Test
    void preservesUploadErrors() throws Exception {
        mvc.perform(get("/missing-part")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
        failure = new MaxUploadSizeExceededException(5_000_000);
        mvc.perform(get("/failure")).andExpect(status().is(413))
                .andExpect(jsonPath("$.error.code").value("FILE_TOO_LARGE"));
    }

    @RestController
    class ProbeController {
        @GetMapping("/failure")
        public void fail() { throw failure; }

        @GetMapping("/missing-part")
        public void missingPart() throws MissingServletRequestPartException {
            throw new MissingServletRequestPartException("image");
        }
    }

    @RestControllerAdvice
    static class TestCommonWebExceptionHandler extends CommonWebExceptionHandler {
    }
}
