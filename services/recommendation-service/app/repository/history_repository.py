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
            raw = f"{last['recommended_at'].isoformat()}|{last['id']}"
            next_cursor = base64.urlsafe_b64encode(raw.encode()).decode().rstrip("=")
        return {"items": [self.present(row) for row in rows], "next_cursor": next_cursor, "has_next": has_next}

    def item(self, user_id, item_id):
        with self.connection.cursor(row_factory=dict_row) as db:
            db.execute("SELECT * FROM recommendation_item WHERE user_id=%s AND id=%s", (user_id,item_id))
            row = db.fetchone()
        if row is None:
            raise ServiceError(404,"RECOMMENDATION_ITEM_NOT_FOUND","That recommendation isn't available.")
        return self.present(row)

    @staticmethod
    def present(row):
        snapshot = row["snapshot"]
        return {**snapshot, "recommendation_item_id":row["id"], "skin_report_id":row["skin_report_id"],
            "algorithm_version":row["algorithm_version"], "recommended_at":row["recommended_at"],
            "rank":row["rank"], "final_score":row["final_score"], "risk_score":row["risk_score"],
            "mention_count":snapshot.get("mention_count"), "ad_ratio":snapshot.get("ad_ratio"),
            "score_detail":snapshot}
