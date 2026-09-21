package com.seoulection.product.adapter.in.web;

import com.seoulection.configuration.security.SecurityExceptionAdvice;
import com.seoulection.config.ProductExceptionAdvice;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ExceptionAdviceOrderTest {
    @Test
    void securityErrorsAreHandledBeforeInheritedCatchAll() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new ProbeController())
                .setControllerAdvice(new ServiceAdvice(), new SecurityExceptionAdvice()).build();
        mvc.perform(get("/redis")).andExpect(status().isServiceUnavailable());
    }

    @RestControllerAdvice
    @Order(0)
    static class ServiceAdvice extends ProductExceptionAdvice {}

    @RestController
    static class ProbeController {
        @GetMapping("/redis")
        public void redis() { throw new RedisConnectionFailureException("unavailable"); }
    }
}
