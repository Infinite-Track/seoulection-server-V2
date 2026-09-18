package com.seoulection.product.presentation;

import com.seoulection.configuration.security.AuthenticatedUser;
import com.seoulection.experiment.GuestRecommendationExperiment;
import com.seoulection.product.application.service.ProductService;
import com.seoulection.product.domain.exception.ProductException;
import com.seoulection.product.presentation.dto.request.GuestProductDetailRequest;
import com.seoulection.product.presentation.dto.request.GuestSurveyRecommendRequest;
import com.seoulection.product.presentation.dto.request.ProductRecommendRequest;
import com.seoulection.product.presentation.dto.response.ProductCatalogSliceResponse;
import com.seoulection.product.presentation.dto.response.ProductDetailResponse;
import com.seoulection.product.presentation.dto.response.ProductRecommendResponse;
import com.seoulection.recommendation.application.RecommendationProductDetailService;
import com.seoulection.recommendation.presentation.dto.RecommendationProductDetailResponse;
import com.seoulection.survey.application.dto.command.SubmitSurveyCommand;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;
    private final RecommendationProductDetailService recommendationProductDetailService;
    private final GuestRecommendationExperiment guestRecommendationExperiment;

    /**
     * 공개 엔드포인트 — 상품 기본 목록 및 상품명·브랜드·카테고리 검색.
     *
     * <p>{@code sort}: {@code price_asc} · {@code price_desc} · {@code best_match}(기본). 가격이 없는
     * 상품은 방향과 무관하게 뒤로 밀린다. 정렬을 바꾸면 커서도 무효다 — 새 정렬로 첫 페이지부터 다시 받아야 한다.
     */
    @GetMapping
    public ProductCatalogSliceResponse getProducts(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size
    ) {
        return ProductCatalogSliceResponse.from(
                productService.getProducts(name, brand, category, sort, cursor, size)
        );
    }

    /** 보호 엔드포인트. 추천은 토큰이 지목한 사용자 소유의 리포트에 대해서만 수행된다. */
    @PostMapping("/recommend")
    public ProductRecommendResponse recommend(@RequestBody ProductRecommendRequest request,
                                              @AuthenticationPrincipal AuthenticatedUser user) {
        return ProductRecommendResponse.from(
                productService.recommend(
                        user.userId(),
                        request.skinReportId(),
                        request.limit(),
                        request.algorithm(),
                        request.category()
                )
        );
    }

    /** 공개 엔드포인트 — 상품 단건 조회는 로그인 없이 가능하다. */
    @GetMapping("/{productId}")
    public ProductDetailResponse getProduct(@PathVariable String productId) {
        return ProductDetailResponse.from(productService.getProduct(productId));
    }

    /**
     * 공개 엔드포인트 — 비회원 "설문만" 추천. 로그인·사진 분석 없이 이번 요청의 설문 답만으로 계산한다.
     *
     * <p>여기 실린 답은 <b>서버에 저장되지 않는다</b> — 재방문해도 다시 입력해야 한다. 로그인이 없어
     * 요청자를 구분할 방법이 IP뿐이라, 남용 방지는 IP 기준 rate limit으로 한다
     * ({@code ProductService.consumeGuestRecommendQuota}).
     */
    @PostMapping("/guest-recommend")
    public ProductRecommendResponse guestRecommend(
            @Valid @RequestBody GuestSurveyRecommendRequest request,
            @RequestHeader(value = "X-PostHog-Distinct-Id", required = false) String postHogDistinctId,
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest httpRequest
    ) {
        requireGuestExperimentAccess(user, postHogDistinctId);
        List<SubmitSurveyCommand.AnswerInput> answers = request.answers().stream()
                .map(a -> new SubmitSurveyCommand.AnswerInput(a.questionKey(), a.codes()))
                .toList();
        return ProductRecommendResponse.from(
                productService.recommendForGuestSurvey(
                        clientIp(httpRequest),
                        request.avoidances(),
                        answers,
                        request.limit(),
                        request.algorithm(),
                        request.category()
                )
        );
    }

    /**
     * 공개 엔드포인트 — 비회원 큐레이션 상세. guest-recommend 응답에서 받은 매칭 정보를 그대로
     * 실어 보내면, 배치를 저장하지 않고도 "Why it fits" 비교를 계산해 회원과 동일한 상세를 반환한다.
     */
    @PostMapping("/guest-recommend/detail")
    public RecommendationProductDetailResponse guestRecommendDetail(
            @Valid @RequestBody GuestProductDetailRequest request,
            @RequestHeader(value = "X-PostHog-Distinct-Id", required = false) String postHogDistinctId,
            @AuthenticationPrincipal AuthenticatedUser user,
            HttpServletRequest httpRequest
    ) {
        requireGuestExperimentAccess(user, postHogDistinctId);
        return RecommendationProductDetailResponse.from(
                recommendationProductDetailService.getGuestDetail(request, clientIp(httpRequest))
        );
    }

    /** 회원은 항상 허용하고, 비회원만 서버에서 같은 PostHog ID로 test 배정인지 다시 확인한다. */
    private void requireGuestExperimentAccess(AuthenticatedUser user, String postHogDistinctId) {
        if (user != null) {
            return;
        }
        if (!guestRecommendationExperiment.evaluate(postHogDistinctId).allowsGuestRecommendation()) {
            throw new ProductException(
                    ProductException.Reason.GUEST_RECOMMENDATION_LOGIN_REQUIRED,
                    "Guest recommendation rejected because the server-side experiment assignment was not test"
            );
        }
    }

    /** 리버스 프록시 뒤에서도 실제 클라이언트 IP를 얻으려고 X-Forwarded-For를 우선 본다. */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
