package com.seoulection.productevent.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.productevent.application.service.ProductEventService;
import com.seoulection.productevent.domain.ProductEventSource;
import com.seoulection.productevent.domain.ProductEventType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/product-events")
@RequiredArgsConstructor
public class ProductEventController {

    private final ProductEventService service;

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void record(
            @Valid @RequestBody RecordProductEventRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        service.record(
                user.userId(),
                request.productId(),
                request.recommendationItemId(),
                request.eventType(),
                request.source()
        );
    }

    public record RecordProductEventRequest(
            @NotBlank @Size(max = 64) String productId,
            Long recommendationItemId,
            @NotNull ProductEventType eventType,
            @NotNull ProductEventSource source
    ) {}
}
