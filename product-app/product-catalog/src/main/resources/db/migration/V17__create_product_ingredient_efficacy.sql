-- 제품 효능과 성분↔효능 연결(N:M) — V1 api-server V21__extend_product_efficacies.sql +
-- V22__create_product_ingredient_efficacy.sql 의 **최종 스키마**.
--
-- V1 의 V22 는 운영에 Hibernate 가 먼저 만들어 둔 레거시 연결 테이블(컬럼명·타입이 다른)을 고쳐 쓰는
-- 분기가 대부분이다. product-db 에는 그 레거시가 없으므로 최종 형태만 만든다. V21 이 추가했다가 V22 가
-- 지운 product_efficacies.contributing_ingredients 도 같은 이유로 만들지 않는다.
--
-- 🔴 V1 V22 의 마지막 줄 `drop table product_inci_analysis` 는 **포팅하지 않았다.**
--    product-catalog 가 아직 그 테이블을 읽는다(ProductInciAnalysisJpaEntity, ddl-auto=validate) —
--    지금 지우면 product-service 가 기동하지 못한다. 상세 조회를 정규화 테이블로 옮기는 코드와 함께 지운다.
create table if not exists product_efficacies (
    id integer primary key,
    product_catalog_id varchar(64) not null references products_catalog(id) on delete cascade,
    content text,
    contributing_ingredient_count integer not null default 0,
    composite_strength varchar(32),
    best_evidence_level varchar(32)
);

-- 테이블이 이미 있던 DB(파이프라인 적재분은 id·product_catalog_id·content 뿐이다)도 같은 구조로 만든다.
alter table product_efficacies
    add column if not exists contributing_ingredient_count integer not null default 0,
    add column if not exists composite_strength varchar(32),
    add column if not exists best_evidence_level varchar(32);

create table if not exists product_ingredient_efficacy (
    product_ingredient_id bigint  not null references product_ingredient(id) on delete cascade,
    product_efficacy_id   integer not null references product_efficacies(id) on delete cascade,
    primary key (product_ingredient_id, product_efficacy_id)
);

create index if not exists ix_product_ingredient_efficacy_efficacy
    on product_ingredient_efficacy (product_efficacy_id);
