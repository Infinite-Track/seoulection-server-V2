import unittest
from types import SimpleNamespace
from unittest.mock import MagicMock, patch

from app.services.recommendation_service import RecommendationService, match_score_bucket


class RecommendationServiceTest(unittest.TestCase):
    @staticmethod
    def scored(product_id, match_score, risk_penalty=0.0, skin_type_score=0.0):
        return {
            "product_id": product_id,
            "final_score": match_score,
            "match_score": match_score,
            "risk_penalty": risk_penalty,
            "skin_type_score": skin_type_score,
        }

    @patch("app.services.recommendation_service.score_product")
    def test_ranks_by_match_bucket_then_low_risk_then_skin_type(self, score_product):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {"product_id": "lower-match", "product_name": "a", "category": "Serum"},
            {"product_id": "higher-risk", "product_name": "b", "category": "Serum"},
            {"product_id": "lower-skin-type", "product_name": "c", "category": "Serum"},
            {"product_id": "best-tie", "product_name": "d", "category": "Serum"},
            {"product_id": "higher-bucket", "product_name": "e", "category": "Serum"},
        ]
        exclusion_repository.find_product_ids.return_value = set()
        scores = {
            "lower-match": self.scored("lower-match", 0.89, 0.0, 1.0),
            "higher-risk": self.scored("higher-risk", 0.904, 0.2, 1.0),
            "lower-skin-type": self.scored("lower-skin-type", 0.901, 0.1, 0.4),
            "best-tie": self.scored("best-tie", 0.909, 0.1, 0.8),
            "higher-bucket": self.scored("higher-bucket", 0.91, 0.9, 0.0),
        }
        score_product.side_effect = lambda **kwargs: dict(scores[kwargs["product"]["product_id"]])
        service = RecommendationService(product_repository, exclusion_repository)

        results = service.recommend(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=10,
        )

        self.assertEqual(
            ["higher-bucket", "best-tie", "lower-skin-type", "higher-risk", "lower-match"],
            [item["product_id"] for item in results],
        )

    def test_match_score_bucket_uses_one_percentage_point_intervals(self):
        self.assertEqual(82, match_score_bucket(0.82))
        self.assertEqual(82, match_score_bucket(0.829999))
        self.assertEqual(83, match_score_bucket(0.83))

    @patch("app.services.recommendation_service.score_product")
    def test_excludes_recent_products_and_stores_only_selected_results(
            self,
            score_product,
    ):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "product-1",
                "product_name": "first serum",
                "category": "Serum",
                "score": 0.99,
            },
            {
                "product_id": "product-2",
                "product_name": "second serum",
                "category": "Serum",
                "score": 0.40,
            },
            {
                "product_id": "product-3",
                "product_name": "third serum",
                "category": "Serum",
                "score": 0.80,
            },
        ]
        exclusion_repository.find_product_ids.return_value = {"product-1"}
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "product_name": kwargs["product"]["product_name"],
            "category": kwargs["product"]["category"],
            "final_score": kwargs["product"]["score"],
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[SimpleNamespace(key="acne_score", score=0.8)],
            limit=2,
        )

        self.assertEqual(
            ["product-3", "product-2"],
            [product["product_id"] for product in results],
        )
        product_repository.find_all.assert_called_once_with(
            limit=500, avoid_ingredient_groups=(), avoid_ingredient_names=())
        exclusion_repository.find_product_ids.assert_called_once_with(skin_report_id=11)
        exclusion_repository.add.assert_called_once_with(
            skin_report_id=11,
            product_ids=["product-3", "product-2"],
        )
        self.assertEqual(2, score_product.call_count)
        self.assertEqual(
            "v2.2",
            score_product.call_args.kwargs["match_algorithm"].version,
        )

    @patch("app.services.recommendation_service.score_product")
    def test_filters_products_for_selected_category(self, score_product):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "serum-1",
                "product_name": "Calming Ampoule",
                "category": "Ampoule",
                "score": 0.9,
            },
            {
                "product_id": "toner-1",
                "product_name": "Hydrating Toner",
                "category": "Toner",
                "score": 0.8,
            },
        ]
        exclusion_repository.find_product_ids.return_value = set()
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "final_score": kwargs["product"]["score"],
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=5,
            category="treatments",
        )

        self.assertEqual(["serum-1"], [product["product_id"] for product in results])
        self.assertEqual(1, score_product.call_count)
        exclusion_repository.add.assert_called_once_with(
            skin_report_id=11,
            product_ids=["serum-1"],
        )

    @patch("app.services.recommendation_service.score_product")
    def test_all_returns_global_top_limit_regardless_of_category(self, score_product):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            # treatment-low는 treatments 카테고리에서 유일한 저점 항목이지만, all은
            # 카테고리별로 자리를 보장하지 않고 전체 점수 상위 limit개만 뽑는다 —
            # 그래서 아래에서 limit=2일 때 제외돼야 한다.
            {
                "product_id": "treatment-low",
                "product_name": "Calming Serum",
                "category": "Serum",
                "score": 0.5,
            },
            {
                "product_id": "treatment-high",
                "product_name": "Repair Ampoule",
                "category": "Ampoule",
                "score": 0.9,
            },
            {
                "product_id": "toner-high",
                "product_name": "Hydrating Toner",
                "category": "Toner",
                "score": 0.8,
            },
        ]
        exclusion_repository.find_product_ids.return_value = set()
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "product_name": kwargs["product"]["product_name"],
            "category": kwargs["product"]["category"],
            "final_score": kwargs["product"]["score"],
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=2,
            category="all",
        )

        self.assertEqual(
            ["treatment-high", "toner-high"],
            [product["product_id"] for product in results],
        )

    @patch("app.services.recommendation_service.score_product")
    def test_each_result_carries_the_tab_category_it_belongs_to(self, score_product):
        # 응답이 평면 목록이라 프론트가 탭을 나누려면 항목마다 이 값이 있어야 한다.
        # 카탈로그 원본 category("Ampoule")가 아니라 분류 결과("treatments")다.
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "ampoule-1",
                "product_name": "Repair Ampoule",
                "category": "Ampoule",
                "score": 0.9,
            },
            {
                "product_id": "mask-1",
                "product_name": "Overnight Mask",
                "category": "Mask",
                "score": 0.8,
            },
        ]
        exclusion_repository.find_product_ids.return_value = set()
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "product_name": kwargs["product"]["product_name"],
            "category": kwargs["product"]["category"],
            "final_score": kwargs["product"]["score"],
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=10,
            category="all",
        )

        self.assertEqual(
            [("ampoule-1", "treatments"), ("mask-1", "face masks")],
            [
                (product["product_id"], product["recommendation_category"])
                for product in results
            ],
        )

    @patch("app.services.recommendation_service.score_product")
    def test_avoidances_are_hard_filtered_via_pregnancy_risk_flag(
            self,
            score_product,
    ):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "retinol-serum",
                "product_name": "Retinol Serum",
                "category": "Serum",
                "pregnancy_risk": 1,
            },
            {
                "product_id": "gentle-toner",
                "product_name": "Gentle Toner",
                "category": "Toner",
                "pregnancy_risk": 0,
            },
        ]
        exclusion_repository.find_product_ids.return_value = set()
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"],
            "product_name": kwargs["product"]["product_name"],
            "category": kwargs["product"]["category"],
            "final_score": -9999.0 if kwargs["filter_reasons"] else 0.5,
            "filtered": bool(kwargs["filter_reasons"]),
            "filter_reasons": kwargs["filter_reasons"],
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[],
            limit=5,
            avoidances=["PREGNANT"],
        )

        # 후보가 limit(5)보다 적어도 하드 필터에 걸린 상품으로 자리를 채우지 않는다.
        self.assertEqual(["gentle-toner"], [product["product_id"] for product in results])
        self.assertFalse(results[0]["filtered"])

    @patch("app.services.recommendation_service.score_product")
    def test_uses_categories_as_final_user_features(
            self,
            score_product,
    ):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "serum-1",
                "product_name": "Calming Serum",
                "category": "Serum",
            },
        ]
        exclusion_repository.find_product_ids.return_value = set()
        score_product.return_value = {
            "product_id": "serum-1",
            "product_name": "Calming Serum",
            "category": "Serum",
            "final_score": 0.5,
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        service.recommend(
            user_id=7,
            skin_report_id=11,
            skin_type_code="dry",
            categories=[
                SimpleNamespace(key="water_score", score=0.9),
                SimpleNamespace(key="rough_score", score=0.4),
            ],
        )

        self.assertEqual(
            {"water_score": 0.9, "rough_score": 0.4},
            score_product.call_args.kwargs["user_features"],
        )

    def test_new_skin_report_does_not_inherit_previous_report_exclusions(self):
        # 제외 목록은 리포트 단위다 — 새 리포트로 요청하면 그 리포트의 키만 본다.
        product_repository = MagicMock()
        product_repository.find_all.return_value = []
        exclusion_repository = MagicMock()
        exclusion_repository.find_product_ids.return_value = set()
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        service.recommend(user_id=7, skin_report_id=12, skin_type_code="", categories=[])

        exclusion_repository.find_product_ids.assert_called_once_with(skin_report_id=12)

    @patch("app.services.recommendation_service.score_product")
    def test_guest_request_without_user_id_skips_exclusion_repository_entirely(
            self,
            score_product,
    ):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {
                "product_id": "serum-1",
                "product_name": "Calming Serum",
                "category": "Serum",
            },
        ]
        score_product.return_value = {
            "product_id": "serum-1",
            "product_name": "Calming Serum",
            "category": "Serum",
            "final_score": 0.5,
        }
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=None,
            skin_type_code="",
            categories=[SimpleNamespace(key="water_score", score=0.4)],
        )

        self.assertEqual(["serum-1"], [product["product_id"] for product in results])
        # 신원이 없으니 제외 목록을 읽지도, 이번 결과를 기록하지도 않는다 —
        # Redis에 흔적을 안 남기는 게 stateless 요구사항의 핵심이다.
        exclusion_repository.find_product_ids.assert_not_called()
        exclusion_repository.add.assert_not_called()

    @patch("app.services.recommendation_service.score_product")
    def test_guest_requested_exclusions_skip_seen_products_without_touching_history(self, score_product):
        product_repository = MagicMock()
        exclusion_repository = MagicMock()
        product_repository.find_all.return_value = [
            {"product_id": "seen-1", "product_name": "a", "category": "Serum"},
            {"product_id": "new-1", "product_name": "b", "category": "Serum"},
        ]
        score_product.side_effect = lambda **kwargs: {
            "product_id": kwargs["product"]["product_id"], "final_score": 0.5}
        service = RecommendationService(
            product_repository=product_repository,
            recommendation_exclusion_repository=exclusion_repository,
        )

        results = service.recommend(
            user_id=None,
            skin_type_code=None,
            categories=[SimpleNamespace(key="pores_score", score=0.4)],
            requested_excluded_product_ids=["seen-1"],
        )

        # "더 보기" — 이미 본 상품은 빠지고, 비회원이라 서버 이력은 읽지도 쓰지도 않는다.
        self.assertEqual(["new-1"], [product["product_id"] for product in results])
        exclusion_repository.find_product_ids.assert_not_called()
        exclusion_repository.add.assert_not_called()


if __name__ == "__main__":
    unittest.main()
