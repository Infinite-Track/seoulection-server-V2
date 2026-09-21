"""Explicit, transactional migrations for this service's database only."""
from pathlib import Path
import hashlib
from app.db.postgres import get_connection


def migrate():
    with get_connection() as connection:
        with connection.cursor() as cursor:
            cursor.execute("SELECT pg_advisory_xact_lock(83512974)")
            cursor.execute("CREATE TABLE IF NOT EXISTS recommendation_schema_history(version text PRIMARY KEY, checksum text NOT NULL)")
            for path in sorted((Path(__file__).resolve().parents[1]/"migrations").glob("*.sql")):
                sql = path.read_text()
                checksum = hashlib.sha256(sql.encode()).hexdigest()
                cursor.execute("SELECT checksum FROM recommendation_schema_history WHERE version=%s", (path.name,))
                old = cursor.fetchone()
                if old:
                    if old[0] != checksum:
                        raise RuntimeError(f"Applied migration changed: {path.name}")
                    continue
                cursor.execute(sql)
                cursor.execute("INSERT INTO recommendation_schema_history VALUES(%s,%s)", (path.name,checksum))

if __name__ == "__main__":
    migrate()
