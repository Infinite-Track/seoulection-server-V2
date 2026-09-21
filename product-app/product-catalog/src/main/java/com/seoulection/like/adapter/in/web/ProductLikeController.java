package com.seoulection.like.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.like.application.service.ProductLikeService;
import com.seoulection.like.adapter.in.web.dto.ProductLikeStatusResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products/{productId}/like")
@RequiredArgsConstructor
public class ProductLikeController {

    private final ProductLikeService productLikeService;

    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void add(
            @PathVariable String productId,
            @RequestBody(required = false) ProductLikeActionRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        if (request == null) {
            productLikeService.add(user.userId(), productId);
        } else {
            productLikeService.add(user.userId(), productId, request);
        }
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(
            @PathVariable String productId,
            @RequestBody(required = false) ProductLikeActionRequest request,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        if (request == null) {
            productLikeService.remove(user.userId(), productId);
        } else {
            productLikeService.remove(user.userId(), productId, request);
        }
    }

    @GetMapping
    public ProductLikeStatusResponse getStatus(
            @PathVariable String productId,
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return ProductLikeStatusResponse.from(
                productLikeService.getStatus(user.userId(), productId)
        );
    }
}
