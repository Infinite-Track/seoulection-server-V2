from __future__ import annotations

from dataclasses import dataclass
from typing import Protocol


DEFAULT_ALGORITHM_VERSION = "v2.2"


@dataclass(frozen=True)
class MatchComponents:
    dot_product: float
    cosine_similarity: float
    need_weighted_product_strength: float


class MatchAlgorithm(Protocol):
    version: str
    excluded_features: frozenset[str]

    def calculate(self, components: MatchComponents) -> float:
        ...


@dataclass(frozen=True)
class CosineStrengthAlgorithm:
    version: str = "v1"
    excluded_features: frozenset[str] = frozenset()

    def calculate(self, components: MatchComponents) -> float:
        return (
            components.cosine_similarity
            * components.need_weighted_product_strength
        )


@dataclass(frozen=True)
class NormalizedDotProductAlgorithm:
    version: str = "v2"
    excluded_features: frozenset[str] = frozenset()

    def calculate(self, components: MatchComponents) -> float:
        return components.need_weighted_product_strength


@dataclass(frozen=True)
class SurveyAwareDotProductAlgorithm(NormalizedDotProductAlgorithm):
    """사진·설문 모두 동일한 10개 피부 지표로 계산하는 기본 알고리즘."""

    version: str = "v2.1"
    excluded_features: frozenset[str] = frozenset()


@dataclass(frozen=True)
class TopConcernWeightedAlgorithm(NormalizedDotProductAlgorithm):
    """v2.1과 같은 계산에, 필요도를 제곱해 큰 고민일수록 더 크게 반영한다(고민 순서 반영).
    균등 가중이면 여러 지표에 두루 걸친 제품이 가장 큰 고민 하나를 직접 겨냥한 제품을 이긴다.
    순위에 고정 배수를 주면 71점과 72점 같은 근소한 차이도 2배로 벌어지므로, 필요도 자체의
    거듭제곱을 쓴다 — 필요도 0.9와 0.5는 3.2배로 벌어지고 0.29와 0.28은 1.07배로 남는다."""

    version: str = "v2.2"
    excluded_features: frozenset[str] = frozenset()
    need_exponent: float = 2.0


MATCH_ALGORITHM_REGISTRY: dict[str, MatchAlgorithm] = {
    algorithm.version: algorithm
    for algorithm in (
        CosineStrengthAlgorithm(),
        NormalizedDotProductAlgorithm(),
        SurveyAwareDotProductAlgorithm(),
        TopConcernWeightedAlgorithm(),
    )
}

DEFAULT_MATCH_ALGORITHM = MATCH_ALGORITHM_REGISTRY[DEFAULT_ALGORITHM_VERSION]


def resolve_match_algorithm(version: str | None) -> MatchAlgorithm:
    key = (version or DEFAULT_ALGORITHM_VERSION).strip().lower()

    try:
        return MATCH_ALGORITHM_REGISTRY[key]
    except KeyError as error:
        supported = ", ".join(sorted(MATCH_ALGORITHM_REGISTRY))
        raise ValueError(
            f"Unsupported recommendation algorithm: {version}. "
            f"Supported algorithms: {supported}"
        ) from error
