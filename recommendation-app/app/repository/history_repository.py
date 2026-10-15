import base64
from datetime import datetime, timezone
from psycopg.rows import dict_row
from psycopg.types.json import Jsonb
from app.core.errors import ServiceError


def decode_cursor(cursor):
    if not cursor:
        return None
    try:
        stamp, identifier = base64.b64decode(cursor + "=" * (-len(cursor) % 4), altchars=b"-_", validate=True).decode().rsplit("|", 1)
        stamp = datetime.fromisoformat(stamp.replace("Z", "+00:00"))
        identifier = int(identifier)
        if stamp.tzinfo is None or identifier <= 0:
            raise ValueError()
        return stamp, identifier
    except (ValueError, UnicodeError):
        raise ServiceError(400, "INVALID_CURSOR", "That recommendation cursor isn't valid.")

def encode_cursor(stamp, identifier):
    raw = f"{stamp.isoformat()}|{identifier}"
    return base64.urlsafe_b64encode(raw.encode()).decode().rstrip("=")

class HistoryRepository:
    def __init__(self, connection):
        self.connection = connection

    def record(self, user_id, report_id, algorithm, results):
        now = datetime.now(timezone.utc)
        with self.connection.cursor() as cursor:
            for rank, result in enumerate(results, 1):
                cursor.execute("""INSERT INTO recommendation_item
                    (user_id, skin_report_id, algorithm_version, recommended_at, product_id, rank, final_score, risk_score, snapshot)
                    VALUES (%s,%s,%s,%s,%s,%s,%s,%s,%s) RETURNING id""",
                    (user_id, report_id, algorithm, now, result["product_id"], rank,
                     result["final_score"], result["risk_penalty"], Jsonb(dict(result))))
                result["recommendation_item_id"] = cursor.fetchone()[0]
        return results

    def first_pick_product_ids(self, user_id, product_ids):
        """주어진 상품 중 이 사용자가 **가장 최근 피부 리포트에서 처음 받은 추천**에 들어 있던 것(V1 #66).

        "처음"인 이유: 같은 리포트로 다시 추천받으면 이미 본 상품을 제외하고 새 상품을 준다(exclusion). 홈에서
        "추천됨"으로 표시할 것은 그 리포트의 첫 결과 — 가장 잘 맞는다고 판단된 상품들이다.
        """
        ids = [p for p in dict.fromkeys(product_ids) if p]
        if not ids:
            return []
        with self.connection.cursor() as db:
            db.execute("""
                SELECT DISTINCT i.product_id
                FROM recommendation_item i
                WHERE i.user_id = %s
                  AND i.product_id = ANY(%s)
                  AND i.skin_report_id = (
                      SELECT max(latest.skin_report_id) FROM recommendation_item latest WHERE latest.user_id = %s)
                  AND i.recommended_at = (
                      SELECT min(f.recommended_at) FROM recommendation_item f
                      WHERE f.user_id = %s AND f.skin_report_id = i.skin_report_id)
                """, (user_id, ids, user_id, user_id))
            return sorted(row[0] for row in db.fetchall())

    def page(self, user_id, cursor, size):
        point = decode_cursor(cursor)
        with self.connection.cursor(row_factory=dict_row) as db:
            sql = "SELECT * FROM recommendation_item WHERE user_id=%s"
            args = [user_id]
            if point:
                sql += " AND (recommended_at,id)<(%s,%s)"
                args.extend(point)
            db.execute(sql + " ORDER BY recommended_at DESC,id DESC LIMIT %s", (*args, size+1))
            rows = db.fetchall()
        has_next = len(rows)>size
        rows = rows[:size]
        next_cursor = None
        if has_next:
            last = rows[-1]
            next_cursor = encode_cursor(last['recommended_at'], last['id'])
        return {"items": [self.present(row) for row in rows], "next_cursor": next_cursor, "has_next": has_next}

    def report_summaries(self, user_id, cursor, size):
        """이 사용자가 추천을 받은 피부 리포트를 마지막 추천 시각 최신순(같으면 리포트 id 역순)으로 size+1 개까지.
        커서는 (마지막 추천 시각, 리포트 id) 다 — 이력 item 커서와 같은 모양으로 싣는다."""
        point = decode_cursor(cursor)
        with self.connection.cursor(row_factory=dict_row) as db:
            sql = """SELECT skin_report_id, max(recommended_at) AS last_recommended_at
                     FROM recommendation_item WHERE user_id=%s GROUP BY skin_report_id"""
            args = [user_id]
            if point:
                sql += " HAVING (max(recommended_at), skin_report_id) < (%s,%s)"
                args.extend(point)
            db.execute(sql + " ORDER BY last_recommended_at DESC, skin_report_id DESC LIMIT %s", (*args, size + 1))
            return db.fetchall()

    def report_items(self, user_id, report_ids):
        """이 사용자의 해당 리포트들로 받은 추천 item 전부(순서 없음)."""
        ids = list(dict.fromkeys(report_ids))
        if not ids:
            return []
        with self.connection.cursor(row_factory=dict_row) as db:
            db.execute("SELECT * FROM recommendation_item WHERE user_id=%s AND skin_report_id = ANY(%s)", (user_id, ids))
            return [self.present(row) for row in db.fetchall()]

    def item(self, user_id, item_id):
        with self.connection.cursor(row_factory=dict_row) as db:
            db.execute("SELECT * FROM recommendation_item WHERE user_id=%s AND id=%s", (user_id,item_id))
            row = db.fetchone()
        if row is None:
            raise ServiceError(404,"RECOMMENDATION_ITEM_NOT_FOUND","That recommendation isn't available.")
        return self.present(row)

    def delete_all_of(self, user_id):
        """회원 탈퇴 — 이 사용자의 추천 이력을 전부 지운다. 몇 번 불러도 결과가 같다(멱등). 지운 건수를 돌려준다."""
        with self.connection.cursor() as db:
            db.execute("DELETE FROM recommendation_item WHERE user_id=%s", (user_id,))
            return db.rowcount

    @staticmethod
    def present(row):
        snapshot = row["snapshot"]
        return {**snapshot, "recommendation_item_id":row["id"], "skin_report_id":row["skin_report_id"],
            "algorithm_version":row["algorithm_version"], "recommended_at":row["recommended_at"],
            "rank":row["rank"], "final_score":row["final_score"], "risk_score":row["risk_score"],
            "mention_count":snapshot.get("mention_count"), "ad_ratio":snapshot.get("ad_ratio"),
            "score_detail":snapshot}
