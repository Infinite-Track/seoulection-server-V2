package com.seoulection.like.presentation;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.like.application.ProductLikeService;
import com.seoulection.like.presentation.dto.ProductLikeHistorySliceResponse;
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
