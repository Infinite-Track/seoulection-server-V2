ALTER TABLE recommendation_item ADD COLUMN final_score numeric(8,3);
ALTER TABLE recommendation_item ADD COLUMN risk_score numeric(8,3);
UPDATE recommendation_item SET
 final_score = (snapshot->>'final_score')::numeric,
 risk_score = coalesce(snapshot->>'risk_penalty', snapshot->>'risk_score')::numeric;
-- Missing or invalid scores require reconciliation, not fabricated zero values.
ALTER TABLE recommendation_item ALTER COLUMN final_score SET NOT NULL;
ALTER TABLE recommendation_item ALTER COLUMN risk_score SET NOT NULL;
