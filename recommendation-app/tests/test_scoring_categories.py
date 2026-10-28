from app.services.service_clients import scoring_categories


def test_uses_recommendation_categories_when_skin_app_sends_them():
    skin = {"categories": [{"key": "melanin_score", "score": 0.78, "level": "bad"}],
            "recommendation_categories": [{"key": "melanin_score", "score": 0.29, "level": "bad"}]}
    assert scoring_categories(skin)[0]["score"] == 0.29


def test_falls_back_to_categories_for_old_skin_app():
    skin = {"categories": [{"key": "melanin_score", "score": 0.78, "level": "bad"}]}
    assert scoring_categories(skin)[0]["score"] == 0.78


def test_guest_detail_scores_come_from_skin_app(monkeypatch):
    import httpx
    from app.api import guest

    class Response:
        def raise_for_status(self): pass
        def json(self): return {"categories": [{"key": "melanin_score", "score": 0.29, "level": "bad"}]}

    sent = {}
    def fake_post(url, headers=None, json=None, timeout=None):
        sent.update(url=url, json=json)
        return Response()
    monkeypatch.setattr(httpx, "post", fake_post)

    scores = guest.recommendation_scores([{"key": "melanin_score", "label": None, "score": 0.78}], ["melanin_score"])

    assert scores[0]["score"] == 0.29
    assert sent["url"].endswith("/internal/v1/recommendation-scores")
    assert sent["json"]["photo_category_keys"] == ["melanin_score"]


def test_guest_detail_falls_back_to_raw_scores_when_skin_app_fails(monkeypatch):
    import httpx
    from app.api import guest

    def failing_post(*args, **kwargs):
        raise httpx.ConnectError("down")
    monkeypatch.setattr(httpx, "post", failing_post)

    raw = [{"key": "melanin_score", "label": None, "score": 0.78}]
    assert guest.recommendation_scores(raw, []) == raw
