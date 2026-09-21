from urllib.parse import quote
from app.scoring.similarity import CONCERN_TARGETS
from app.core.config import settings
from app.services.service_clients import fetch


def _target_key(target):
    """효능 이름을 매칭 키로 — product-catalog 는 표시용("Barrier Repair")으로 주고 CONCERN_TARGETS 는 snake_case 다.
    🔴 이 정규화를 빼면 매칭이 하나도 안 되어 top_features 의 effects 가 조용히 전부 빈다(오류가 나지 않는다)."""
    return (target or "").strip().lower().replace(" ", "_").replace("-", "_")


def detail(snapshot, categories, item_id=None):
    # 상품 상세는 공개 경로라 신원이 필요 없다.
    product=fetch(f"{settings.product_base_url}/api/v1/products/{quote(snapshot['product_id'], safe='')}")
    purchase_links = product.get("purchase_links") or []
    primary_purchase_link = purchase_links[0] if purchase_links else {}
    analysis=product.get("analysis") or {}
    effects={_target_key(e.get("target")):e for e in analysis.get("effects",[])}
    contributions={c["feature"]:c for c in snapshot.get("feature_contributions",[])}
    scores={c["key"]:c["score"] for c in categories}
    features=[]
    matched=snapshot.get("matched_features",[])
    if not matched:
        matched=sorted((f for f, targets in CONCERN_TARGETS.items() if any(t in effects for t in targets)),
                       key=lambda f:scores.get(f+"_score",1.0))[:3]
    for feature in matched[:3]:
        contribution=contributions.get(feature,{})
        features.append({"feature":feature,"skin_score":scores.get(feature+"_score",1.0),
            "contribution":contribution.get("contribution",0),"effects":[
                {"target":effects[t]["target"],"description":effects[t].get("description"),
                 "strength":effects[t].get("compositeStrength"),
                 "evidence_level":effects[t].get("bestEvidenceLevel"),
                 "contributing_ingredients":effects[t].get("contributingIngredients",[])}
                for t in (contribution.get("targets") or CONCERN_TARGETS.get(feature,[])) if t in effects]})
    return {**{k:product.get(k) for k in ["product_id","product_name","brand","category","thumbnail_url",
            "price","content","url","domain","purchase_links","product_reviews","youtuber_reviews","review_summary"]},
        "review_keywords": product.get("review_keywords") or [],
        "url": primary_purchase_link.get("url"),
        "domain": primary_purchase_link.get("domain"),
        "purchase_links": purchase_links,
        "item_id":item_id,"final_score":snapshot.get("final_score",0),"risk_score":snapshot.get("risk_penalty",0),
        "top_features":features,"ingredients":{"declared":analysis.get("declaredIngredients",[]),
            "analyzed":[{snake:ingredient.get(camel) for snake,camel in {
                "inci_name":"inciName","safety_score":"safetyScore","safety_level":"safetyLevel",
                "is_allergen":"isAllergen","allergen_types":"allergenTypes","comedogenicity_rating":"comedogenicityRating",
                "irritancy_potential":"irritancyPotential","pregnancy_safe":"pregnancySafe","found":"found"}.items()}
                for ingredient in analysis.get("analyzedIngredients",[])]}}
