package com.seoulection.product.application.port.out;

import com.seoulection.product.application.dto.ProductReviewResult;
import com.seoulection.product.application.dto.ReviewKeywordResult;
import com.seoulection.product.application.dto.YoutuberReviewResult;
import com.seoulection.product.domain.vo.ProductId;

import java.util.List;

/**
 * 상품 상세에 붙는 리뷰 읽기.
 *
 * <p>세 종류(사용자 리뷰·크리에이터 리뷰·리뷰 키워드)를 한 포트에 둔 이유: 상세 한 번에 늘 셋이 같이 나간다.
 * 포트를 셋으로 가르면 쓰는 쪽이 세 개를 다 주입받을 뿐 갈라서 얻는 것이 없다.
 */
public interface ProductReviewRepository {

    List<ProductReviewResult> findProductReviews(ProductId productId);

    List<YoutuberReviewResult> findYoutuberReviews(ProductId productId);

    List<ReviewKeywordResult> findReviewKeywords(ProductId productId);
}
