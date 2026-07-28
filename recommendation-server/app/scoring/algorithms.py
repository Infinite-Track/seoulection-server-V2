from __future__ import annotations

from dataclasses import dataclass
from typing import Protocol


DEFAULT_ALGORITHM_VERSION = "v2"


@dataclass(frozen=True)
class MatchComponents:
    dot_product: float
    cosine_similarity: float
    need_weighted_product_strength: float


class MatchAlgorithm(Protocol):
    version: str

    def calculate(self, components: MatchComponents) -> float:
        ...


@dataclass(frozen=True)
class CosineStrengthAlgorithm:
    version: str = "v1"

    def calculate(self, components: MatchComponents) -> float:
        return (
            components.cosine_similarity
            * components.need_weighted_product_strength
        )


@dataclass(frozen=True)
class DotProductAlgorithm:
    version: str = "v2"

    def calculate(self, components: MatchComponents) -> float:
        return components.dot_product


MATCH_ALGORITHM_REGISTRY: dict[str, MatchAlgorithm] = {
    algorithm.version: algorithm
    for algorithm in (
        CosineStrengthAlgorithm(),
        DotProductAlgorithm(),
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
