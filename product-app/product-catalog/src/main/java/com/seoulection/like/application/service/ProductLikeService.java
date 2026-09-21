package com.seoulection.like.application.service;

import com.seoulection.like.application.dto.ProductLikeStatusResult;
import com.seoulection.like.application.dto.ProductLikeHistoryItemResult;
import com.seoulection.like.application.dto.ProductLikeHistorySliceResult;
import com.seoulection.like.domain.entity.ProductLike;
import com.seoulection.like.domain.exception.ProductLikeException;
import com.seoulection.like.application.port.out.ProductLikeRepository;
import com.seoulection.like.domain.vo.ProductLikeCursor;
import com.seoulection.like.domain.vo.UserId;
import com.seoulection.like.adapter.in.web.ProductLikeActionRequest;
import com.seoulection.productevent.application.service.ProductEventService;
import com.seoulection.productevent.domain.ProductEventType;
import com.seoulection.productevent.domain.ProductEventSource;
import com.seoulection.product.domain.entity.ProductCatalogSummary;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.application.port.out.ProductCatalogRepository;
import com.seoulection.product.domain.vo.ProductId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ProductLikeService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final ProductLikeRepository productLikeRepository;
    private final ProductCatalogRepository productCatalogRepository;
    private final ProductLikeCursorCodec cursorCodec;
    private final ProductEventService productEventService;

    /** 같은 좋아요 요청이 반복되어도 하나만 저장한다. */
    @Transactional
    public void add(Long rawUserId, String rawProductId) {
        add(rawUserId, rawProductId, null);
    }

    @Transactional
    public void add(Long rawUserId, String rawProductId, ProductLikeActionRequest request) {
        UserId userId = new UserId(rawUserId);
        ProductId productId = new ProductId(rawProductId);

        productCatalogRepository.findById(productId)
                .orElseThrow(() -> new ProductException(
                        ProductException.Reason.PRODUCT_NOT_FOUND,
                        "좋아요 대상 상품 없음 productId=" + productId.value()
                ));

        boolean added = productLikeRepository.addIfAbsent(ProductLike.create(userId, productId));
        if (added) {
            productEventService.record(
                    rawUserId,
                    rawProductId,
                    request == null ? null : request.recommendationItemId(),
                    ProductEventType.LIKED,
                    request == null ? ProductEventSource.PRODUCT_DETAIL : request.sourceOrDefault()
            );
        }
    }

    /** 같은 삭제 요청이 반복되어도 성공으로 처리한다. */
    @Transactional
    public void remove(Long rawUserId, String rawProductId) {
        remove(rawUserId, rawProductId, null);
    }

    @Transactional
    public void remove(Long rawUserId, String rawProductId, ProductLikeActionRequest request) {
        UserId userId = new UserId(rawUserId);
        ProductId productId = new ProductId(rawProductId);

        boolean removed = productLikeRepository.delete(userId, productId);
        if (removed) {
            productEventService.record(
                    rawUserId,
                    rawProductId,
                    request == null ? null : request.recommendationItemId(),
                    ProductEventType.UNLIKED,
                    request == null ? ProductEventSource.PRODUCT_DETAIL : request.sourceOrDefault()
            );
        }
    }

    public ProductLikeStatusResult getStatus(Long rawUserId, String rawProductId) {
        UserId userId = new UserId(rawUserId);
        ProductId productId = new ProductId(rawProductId);

        return new ProductLikeStatusResult(
                productId.value(),
                productLikeRepository.exists(userId, productId)
        );
    }

    public ProductLikeHistorySliceResult getHistory(
            Long rawUserId,
            String encodedCursor,
            Integer requestedSize
    ) {
        UserId userId = new UserId(rawUserId);
        int size = requestedSize == null ? DEFAULT_PAGE_SIZE : requestedSize;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ProductLikeException(
                    ProductLikeException.Reason.INVALID_PAGE_SIZE,
                    "좋아요 이력 size 범위 초과 size=" + size
            );
        }

        ProductLikeCursor cursor = cursorCodec.decode(encodedCursor);
        List<ProductLike> fetched = productLikeRepository.findHistory(
                userId,
                cursor,
                size + 1
        );
        boolean hasNext = fetched.size() > size;
        List<ProductLike> pageLikes = hasNext
                ? new ArrayList<>(fetched.subList(0, size))
                : fetched;

        if (pageLikes.isEmpty()) {
            return new ProductLikeHistorySliceResult(List.of(), null, false);
        }

        Map<String, ProductCatalogSummary> productsById = productCatalogRepository
                .findSummariesByIds(pageLikes.stream()
                        .map(like -> like.productId().value())
                        .toList())
                .stream()
                .collect(Collectors.toMap(
                        ProductCatalogSummary::id,
                        Function.identity()
                ));

        List<ProductLikeHistoryItemResult> items = pageLikes.stream()
                .map(like -> {
                    ProductCatalogSummary product = productsById.get(like.productId().value());
                    return product == null
                            ? null
                            : ProductLikeHistoryItemResult.from(product, like.createdAt());
                })
                .filter(item -> item != null)
                .toList();

        ProductLike lastLike = pageLikes.get(pageLikes.size() - 1);
        String nextCursor = hasNext
                ? cursorCodec.encode(new ProductLikeCursor(
                        lastLike.createdAt(),
                        lastLike.productId().value()
                ))
                : null;

        return new ProductLikeHistorySliceResult(items, nextCursor, hasNext);
    }
}
