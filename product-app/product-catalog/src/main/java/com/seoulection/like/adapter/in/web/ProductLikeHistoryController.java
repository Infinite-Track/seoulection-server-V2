package com.seoulection.like.adapter.in.web;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.like.application.service.ProductLikeService;
import com.seoulection.like.adapter.in.web.dto.ProductLikeHistorySliceResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/product-likes")
@RequiredArgsConstructor
public class ProductLikeHistoryController {

    private final ProductLikeService productLikeService;

    @GetMapping
    public ProductLikeHistorySliceResponse getHistory(
            @AuthenticationPrincipal AuthenticatedUser user,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size
    ) {
        return ProductLikeHistorySliceResponse.from(
                productLikeService.getHistory(user.userId(), cursor, size)
        );
    }
}
