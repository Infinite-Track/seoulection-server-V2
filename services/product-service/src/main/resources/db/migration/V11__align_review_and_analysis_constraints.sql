-- Keep notes; remove unused ingredient confidence/effect-size fields.
ALTER TABLE ingredient_property DROP COLUMN IF EXISTS confidence;
ALTER TABLE ingredient_efficacy_profile DROP COLUMN IF EXISTS confidence;
ALTER TABLE ingredient_efficacy_profile DROP COLUMN IF EXISTS effect_size;
ALTER TABLE product_ingredient_property DROP COLUMN IF EXISTS confidence;

-- PostgreSQL rejects incompatible existing values; no truncation or guessed categories.
ALTER TABLE product_reviews ALTER COLUMN category TYPE varchar(50);
ALTER TABLE product_reviews ALTER COLUMN category SET NOT NULL;
ALTER TABLE product_reviews ALTER COLUMN functional_cosmetic_status TYPE varchar(50);
ALTER TABLE product_reviews ALTER COLUMN positive_tag TYPE varchar(100);
ALTER TABLE product_reviews ALTER COLUMN negative_tag TYPE varchar(100);
ALTER TABLE youtuber_reviews ALTER COLUMN product_id TYPE varchar(64);
ALTER TABLE youtuber_reviews ALTER COLUMN video_url TYPE varchar(2048);
ALTER TABLE youtuber_reviews ALTER COLUMN ad_likelihood TYPE numeric(4,3);
ALTER TABLE youtuber_reviews ADD CONSTRAINT youtuber_reviews_product_id_fkey
    FOREIGN KEY (product_id) REFERENCES products_catalog(id) ON DELETE CASCADE;
ALTER TABLE product_inci_analysis ALTER COLUMN schema_version SET DEFAULT 1;
ALTER TABLE product_inci_analysis ADD CONSTRAINT product_inci_analysis_product_id_fkey
    FOREIGN KEY (product_id) REFERENCES products_catalog(id) ON DELETE CASCADE;
