from app.services.service_clients import scoring_categories


def test_uses_recommendation_categories_when_skin_app_sends_them():
    skin = {"categories": [{"key": "melanin_score", "score": 0.78, "level": "bad"}],
            "recommendation_categories": [{"key": "melanin_score", "score": 0.29, "level": "bad"}]}
    assert scoring_categories(skin)[0]["score"] == 0.29


def test_falls_back_to_categories_for_old_skin_app():
    skin = {"categories": [{"key": "melanin_score", "score": 0.78, "level": "bad"}]}
    assert scoring_categories(skin)[0]["score"] == 0.78
