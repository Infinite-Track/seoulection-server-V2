-- 성분 행 단위 INCI 응답 데이터 — V1 api-server V20__add_product_ingredient_inci_analysis.sql 포팅.
-- 모든 컬럼이 nullable 이다: NULL 은 "분석 안 됨(또는 매칭 실패)"이지 안전·false·0 이 아니다.
alter table product_ingredient
    add column if not exists inci_name text,
    add column if not exists safety_score integer,
    add column if not exists safety_level varchar(32),
    add column if not exists is_allergen boolean,
    add column if not exists allergen_types jsonb,
    add column if not exists comedogenicity_rating integer,
    add column if not exists irritancy_potential varchar(32),
    add column if not exists pregnancy_safe boolean,
    add column if not exists inci_found boolean,
    add column if not exists inci_has_data boolean,
    add column if not exists inci_analyzed_at timestamp with time zone;

create index if not exists ix_product_ingredient_inci_name
    on product_ingredient (inci_name);

create index if not exists ix_product_ingredient_inci_analyzed_at
    on product_ingredient (inci_analyzed_at);
