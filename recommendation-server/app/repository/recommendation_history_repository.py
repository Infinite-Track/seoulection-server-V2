from app.core.config import settings
from datetime import datetime, timezone

class RecommendationHistoryRepository:
    def __init__(self, db):
        self.collection = db[settings.recommendation_history_collection]

    def find_product_ids(self, user_id: int, skin_report_id: int) -> set[str]:
        histories = self.collection.find({
            "user_id": user_id,
            "skin_report_id": skin_report_id,
        })

        product_ids = set()

        for history in histories:
            for product in history.get("products", []):
                product_id = product.get("product_id")

                if product_id:
                    product_ids.add(str(product_id))

        return product_ids


    def save(
            self,
            batch_id,
            user_id: int,
            skin_report_id: int,
            products: list[dict],
    ) -> None:
        self.collection.insert_one({
            "batch_id": str(batch_id),
            "user_id": user_id,
            "skin_report_id": skin_report_id,
            "products": [
                {
                    "product_id": product.get("product_id"),
                    "product_name": product.get("product_name"),
                    "brand": product.get("brand"),
                    "category": product.get("category"),
                    "final_score": product.get("final_score"),
                    "match_score": product.get("match_score"),
                    "skin_type_score": product.get("skin_type_score"),
                    "risk_penalty": product.get("risk_penalty"),
                    "matched_features": product.get("matched_features", []),
                }
                for product in products
            ],
            "created_at": datetime.now(timezone.utc),
        })
