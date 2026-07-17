from app.scoring.scorer import score_product


class RecommendationService:
    def __init__(
            self,
            product_repository,
            recommendation_history_repository,
    ):
        self.product_repository = product_repository
        self.recommendation_history_repository = recommendation_history_repository

    def recommend(
            self,
            batch_id,
            user_id: int,
            skin_report_id: int,
            skin_type_code: str,
            categories: list,
            limit: int = 5,
    ):
        user_features = {
            category.key: category.score
            for category in categories
        }

        excluded_product_ids = self.recommendation_history_repository.find_product_ids(
            user_id=user_id,
            skin_report_id=skin_report_id,
        )


        products = self.product_repository.find_all(limit=500)

        scored_products = []

        for product in products:
            product_id = str(product.get("_id")) if product.get("_id") else None

            if product_id in excluded_product_ids:
                continue

            filter_reasons = []

            scored = score_product(
                user_features=user_features,
                skin_type_code=skin_type_code,
                product=product,
                filter_reasons=filter_reasons,
            )

            scored_products.append(scored)

        scored_products.sort(
            key=lambda item: item["final_score"],
            reverse=True,
        )

        results = scored_products[:limit]

        self.recommendation_history_repository.save(
            batch_id=batch_id,
            user_id=user_id,
            skin_report_id=skin_report_id,
            products=results,
        )

        return results
