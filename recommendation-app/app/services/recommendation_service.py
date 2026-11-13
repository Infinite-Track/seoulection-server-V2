from __future__ import annotations

from app.scoring.algorithms import DEFAULT_MATCH_ALGORITHM, MatchAlgorithm
from app.scoring.hard_filter import apply_hard_filter
from app.scoring.scorer import score_product


PRODUCT_CATEGORY_KEYWORDS = {
    "cleansers": ("cleanser", "cleansing"),
    "toners": ("toner", "mist", "pad"),
    "treatments": (
        "serum",
        "ampoule",
        "essence",
        "retinol",
        "treatment",
        "solution",
        "acne",
        "spot",
        "wrinkle",
    ),
    "moisturizers": (
        "cream",
        "moisturizer",
        "lotion",
        "emulsion",
        "balm",
        "gel",
    ),
    "sunscreens": ("sunscreen", "sun stick"),
    "face_masks": ("mask", "patch"),
}

PRODUCT_CLASSIFICATION_ORDER = (
    "cleansers",
    "sunscreens",
    "face_masks",
    "toners",
    "treatments",
    "moisturizers",
)

# 개인화 적합도 1%p 이내는 실질적으로 비슷한 후보로 보고, 그 안에서는 더 안전한
# 상품을 우선한다. 0~1 점수에 100을 곱한 정수부가 같은 상품이 같은 구간이다.
MATCH_SCORE_BUCKETS_PER_UNIT = 100


def match_score_bucket(score: float) -> int:
    # 부동소수점 표현 때문에 0.82 * 100 이 81.999...가 되는 경계를 보정한다.
    return int((float(score) + 1e-12) * MATCH_SCORE_BUCKETS_PER_UNIT)


def normalize_category(category: str | None) -> str:
    return (category or "all").strip().lower().replace(" ", "_")


def product_category(product: dict) -> str | None:
    searchable = " ".join([
        str(product.get("category") or ""),
        str(product.get("product_name") or ""),
    ]).lower()

    for category in PRODUCT_CLASSIFICATION_ORDER:
        if any(
                keyword in searchable
                for keyword in PRODUCT_CATEGORY_KEYWORDS[category]
        ):
            return category
    return None


def display_category(product: dict) -> str | None:
    """화면 탭이 쓰는 카테고리 이름. 내부 키는 밑줄(face_masks)이지만 API 계약은 공백
    표기(face masks)를 쓴다 — 요청의 product_category와 같은 형식으로 맞춘다.

    ⚠️ ProductScore.category(카탈로그 원본 값: "Serum", "Ampoule"…)와는 다르다. 탭 분류는
    상품명까지 훑는 키워드 매칭의 결과라 원본 카테고리만으로는 알 수 없다 — 그래서 서버가
    계산해서 내려준다(프론트가 키워드 표를 복사하지 않게).
    """
    key = product_category(product)
    return None if key is None else key.replace("_", " ")


def matches_product_category(product: dict, category: str | None) -> bool:
    normalized_category = normalize_category(category)
    if normalized_category == "all":
        return True

    if normalized_category not in PRODUCT_CATEGORY_KEYWORDS:
        raise ValueError(f"지원하지 않는 추천 카테고리입니다: {category}")

    return product_category(product) == normalized_category


class RecommendationService:
    def __init__(
        self,
        product_repository,
        recommendation_exclusion_repository,
    ):
        self.product_repository = product_repository
        self.recommendation_exclusion_repository = (
            recommendation_exclusion_repository
        )

    def recommend(
            self,
            user_id: int | None,
            skin_type_code: str,
            categories: list,
            limit: int = 5,
            match_algorithm: MatchAlgorithm = DEFAULT_MATCH_ALGORITHM,
            category: str | None = None,
            avoidances: list[str] = (),
            persist_exclusions: bool = True,
            avoid_ingredient_groups: list[str] = (),
            avoid_ingredient_names: list[str] = (),
            skin_report_id: int | None = None,
            requested_excluded_product_ids: list[str] = (),
    ):
        # user_id가 없으면 비회원 요청이다 — 신원이 없으니 남길 이력도, 뺄 이력도 없다.
        # (제외 목록 조회·기록을 아예 건드리지 않는다. 대충 지어낸 id로 흉내 내지 않는다 —
        # 그러면 Redis에 그 가짜 id로 뭔가가 남는다.)
        # api-server가 피부 결과 화면과 같은 정책으로 사진·설문을 이미 병합해 보낸다.
        user_features = {category.key: category.score for category in categories}

        # 제외 목록은 피부 리포트 단위다(RecommendationExclusionRepository 주석). 회원 경로는 늘 리포트가 있다.
        exclusion_scope = skin_report_id if user_id is not None else None
        # 비회원은 서버에 이력이 없다 — 같은 방문에서 이미 본 상품 id 를 클라이언트가 보내면("10개 더 보기") 후보에서 뺀다.
        excluded_product_ids = set(requested_excluded_product_ids) | (
            self.recommendation_exclusion_repository.find_product_ids(
                skin_report_id=exclusion_scope,
            )
            if exclusion_scope is not None
            else set()
        )

        # 성분 선호(설문의 그룹 + 이름으로 고른 성분). 판정은 상품 쪽이 끝내서 avoided_ingredient_hit 으로 돌려준다.
        products = self.product_repository.find_all(
            limit=500,
            avoid_ingredient_groups=avoid_ingredient_groups,
            avoid_ingredient_names=avoid_ingredient_names,
        )
        products = [
            product
            for product in products
            if matches_product_category(product, category)
        ]

        scored_products = []

        for product in products:
            product_id = product.get("product_id")

            if product_id in excluded_product_ids:
                continue

            filter_reasons = apply_hard_filter(avoidances, product)
            # 하드 필터에 걸린 상품은 점수만 깎아 두면 후보가 limit보다 적은 카테고리에서 그대로
            # 결과에 섞여 나간다(클라이언트는 filtered를 보지 않는다). 후보에서 아예 뺀다.
            if filter_reasons:
                continue

            scored = score_product(
                user_features=user_features,
                skin_type_code=skin_type_code,
                product=product,
                filter_reasons=filter_reasons,
                match_algorithm=match_algorithm,
            )
            # 응답이 평면 목록이라, 어느 탭에 속하는지는 각 항목이 들고 가야 한다.
            scored["recommendation_category"] = display_category(product)

            scored_products.append(scored)

        # 서로 의미와 단위가 다른 값을 가중합하지 않고 우선순위가 드러나는 사전식 정렬을 쓴다.
        # 1) 피부 고민 매칭의 1%p 구간이 높은 상품, 2) 같은 구간이면 위험도가 낮은 상품,
        # 3) 그래도 같으면 피부 타입 적합도가 높은 상품 순이다. 원점수와 상품 id 는 모든 조건이
        # 같은 경우 결과 순서를 안정적으로 유지하는 마지막 tie-breaker 다.
        scored_products.sort(
            key=lambda item: (
                -match_score_bucket(item["final_score"]),
                item.get("risk_penalty", 0.0),
                -item.get("skin_type_score", 0.0),
                -item["final_score"],
                str(item.get("product_id") or ""),
            ),
        )

        # limit은 항상 이 요청 전체(카테고리 하나든 all이든)의 총 개수다. all 요청은
        # 점수 상위 limit개를 카테고리 상관없이 그대로 뽑는다 — 그래서 카테고리별
        # 결과 개수가 서로 다를 수 있다(어떤 카테고리는 0개일 수도 있다). 프론트는 이
        # 응답을 category별로 나눠 탭에 채우고, 이후 Retry부터 선택한 카테고리만
        # (그 카테고리 상품 풀 안에서) 다시 top-limit을 요청한다.
        results = scored_products[:limit]

        if exclusion_scope is not None and persist_exclusions:
            self.recommendation_exclusion_repository.add(
                skin_report_id=exclusion_scope,
                product_ids=[product.get("product_id") for product in results],
            )

        return results
