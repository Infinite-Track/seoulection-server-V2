#!/usr/bin/env python3
"""추천 제외 목록(Redis ZSET)의 product_id를 새 카탈로그 id로 옮긴다.

recommendation-server 는 이미 추천한 상품을 30일간 빼려고
`recommendation:excluded-products:{user_id}` ZSET에 카탈로그 id를 담는다
(recommendation_exclusion_repository.py). 카탈로그 id가 재번호되면 그 멤버들이
엉뚱한 상품을 가리켜, 사용자가 안 본 상품이 30일간 추천에서 빠진다.

Postgres 마이그레이션이 남긴 catalog_id_migration 표로 멤버를 치환한다.
표에 없는 멤버는 버린다 — 이미 카탈로그에 없는 죽은 참조이고, 실제로 53개로
줄일 때 정리하지 않은 해외 브랜드 id가 아직 남아 있다.

score(만료 시각)와 키 TTL은 건드리지 않는다. 제외 기간을 늘리거나 줄이면
추천 결과가 달라지므로 id만 바꾸는 게 목적이다.

Postgres 트랜잭션과 원자적으로 묶이지 않으므로 반드시 커밋 뒤에 돌린다.
그 사이의 노출은 "몇 초간 제외 목록이 구 id" 뿐이고, 재실행해도 안전하다
(이미 신 id인 멤버는 표에 old_id로 없으니 그대로 남는다 — --strict 참고).
"""

from __future__ import annotations

import argparse
import csv
import sys
from pathlib import Path

try:
    import redis
except ImportError:  # pragma: no cover
    raise SystemExit("redis 패키지가 필요하다: pip install redis")

KEY_PATTERN = "recommendation:excluded-products:*"


def load_id_map(path: Path) -> dict[str, str]:
    """psql이 뽑아준 old_id,new_id CSV를 읽는다."""
    with path.open(encoding="utf-8") as f:
        rows = list(csv.DictReader(f))
    id_map = {r["old_id"]: r["new_id"] for r in rows}
    if not id_map:
        raise SystemExit(f"변환표가 비어 있다: {path}")
    return id_map


def main() -> int:
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("--id-map", required=True, type=Path,
                   help="old_id,new_id 헤더를 가진 CSV (catalog_id_migration 덤프)")
    p.add_argument("--url", default="redis://localhost:6379/0", help="Redis 접속 URL")
    p.add_argument("--dry-run", action="store_true",
                   help="무엇이 바뀌는지만 출력하고 쓰지 않는다")
    p.add_argument("--strict", action="store_true",
                   help="변환표에 없는 멤버가 있으면 그 키를 건너뛴다(기본은 버림)")
    args = p.parse_args()

    id_map = load_id_map(args.id_map)
    client = redis.from_url(args.url, decode_responses=True)

    keys = sorted(client.scan_iter(match=KEY_PATTERN))
    print(f"대상 키 {len(keys)}개")

    total_kept = total_dropped = total_keys_changed = 0
    for key in keys:
        members = client.zrange(key, 0, -1, withscores=True)
        if not members:
            continue

        remapped: dict[str, float] = {}
        dropped: list[str] = []
        for member, score in members:
            new_id = id_map.get(member)
            if new_id is None:
                dropped.append(member)
                continue
            # 같은 신 id로 두 구 id가 오는 일은 없지만(1:1), 들어오면 더 늦은
            # 만료 시각을 남겨 제외 기간이 줄지 않게 한다.
            remapped[new_id] = max(remapped.get(new_id, score), score)

        ttl = client.ttl(key)
        print(
            f"  {key}: {len(members)}개 -> 변환 {len(remapped)}개"
            f"{f', 버림 {len(dropped)}개 {sorted(dropped)}' if dropped else ''}"
            f"  TTL={ttl}s"
        )
        if args.strict and dropped:
            print("    --strict: 변환표에 없는 멤버가 있어 이 키는 건드리지 않는다")
            continue

        total_kept += len(remapped)
        total_dropped += len(dropped)
        if args.dry_run:
            continue

        pipe = client.pipeline(transaction=True)
        pipe.delete(key)
        if remapped:
            pipe.zadd(key, remapped)
            # delete로 TTL이 날아가므로 원래 남은 시간을 그대로 다시 건다.
            if ttl and ttl > 0:
                pipe.expire(key, ttl)
        pipe.execute()
        total_keys_changed += 1

    verb = "바꿀 예정" if args.dry_run else "바꿈"
    print(f"\n키 {total_keys_changed}개 {verb} — 멤버 유지 {total_kept}개, 버림 {total_dropped}개")
    return 0


if __name__ == "__main__":
    sys.exit(main())
