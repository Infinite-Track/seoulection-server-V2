-- Active functional reviews now live in MongoDB products.function/status.
-- Keep old rows for explicit reconciliation rather than losing existing review data.
alter table product_functional_review rename to product_functional_review_legacy;
