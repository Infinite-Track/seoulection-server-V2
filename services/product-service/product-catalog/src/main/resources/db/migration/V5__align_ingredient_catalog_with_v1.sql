-- 성분 카탈로그 스키마를 V1(api-server) 과 맞춘다.
--
-- 왜: seoulection-admin 이 성분 사전·제품 성분 특성을 이 스키마 위에서 쓴다. V2 는 V4 에서
--     ingredient / product_ingredient 두 개만, 그것도 특성을 컬럼으로 납작하게 만들어 두었다.
--     그래서 "이 제품의 히알루론산은 저분자" 같은 임의 특성을 담을 수 없었다 —
--     담을 수 있는 건 purity 하나뿐이었다.
--
-- 방침: V1 의 property_definition + *_property 구조를 그대로 가져온다. 특성을 컬럼이 아니라
--       행으로 두면 새 특성이 생겨도 마이그레이션이 필요 없다.
--
-- ⚠️ 아래 두 가지는 일부러 V1 과 다르게 둔다(더 엄격한 쪽을 유지):
--    1) varchar 폭은 V2 가 넓다(inci_name 300 vs 200 등). 좁히면 기존 데이터가 잘릴 수 있고,
--       넓은 쪽이 나중에 admin 을 V2 로 옮길 때도 안전하다(좁은 쪽 데이터는 넓은 쪽에 들어간다).
--    2) product_ingredient.notes 컬럼을 남긴다. V1 에는 없고 메모는 특성 행에 달리지만,
--       "이 행 전체에 대한 메모"를 특정 특성(PURITY 등)에 매달면 그 특성을 지울 때 같이 사라진다.
--       옮기려면 순도 없이 메모만 있는 행을 어디에 둘지부터 정해야 해서, 지금은 그대로 둔다.

-- ── 1. 성분 사전 보강 ─────────────────────────────────────────────────
-- V1 은 display_name_ko·family 가 not null 이다. 기존 행이 있을 수 있으므로 먼저 채운다.
-- ⚠️ 한글명이 없으면 INCI 명을 그대로 쓴다 — 화면에 빈 칸 대신 영문이라도 보이는 편이 낫다.
update ingredient set display_name_ko = inci_name where display_name_ko is null;
update ingredient set family = 'UNKNOWN' where family is null;

alter table ingredient alter column display_name_ko set not null;
alter table ingredient alter column family set not null;

-- 대소문자를 구분하지 않는 유일성. V4 의 단순 unique 는 'Water' 와 'WATER' 를 다른 성분으로 본다.
alter table ingredient drop constraint if exists ingredient_inci_name_key;
create unique index if not exists uq_ingredient_inci_name on ingredient (lower(inci_name));

create table if not exists ingredient_alias (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    alias varchar(200) not null,
    alias_type varchar(40) not null default 'SYNONYM',
    unique (ingredient_id, alias)
);
create index if not exists ix_ingredient_alias_lookup on ingredient_alias (lower(alias));

create table if not exists ingredient_effect (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    target_key varchar(80) not null,
    role varchar(20) not null check (role in ('CORE', 'SUPPORT', 'LIMITED')),
    unique (ingredient_id, target_key)
);

-- ── 2. 특성 정의 — 이 프로젝트에서 "특성"의 어휘를 여기 하나로 모은다 ──
-- property_key 를 참조로 묶어 두면 오타로 만들어진 유령 키가 생기지 않는다.
create table if not exists property_definition (
    property_key varchar(80) primary key,
    display_name_ko varchar(100) not null,
    value_type varchar(30) not null,
    value_unit varchar(30),
    description varchar(500)
);

create table if not exists ingredient_property (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    property_key varchar(80) not null references property_definition(property_key),
    value_text text,
    value_min numeric(14,5),
    value_max numeric(14,5),
    value_unit varchar(30),
    source_id bigint,
    confidence numeric(5,4),
    notes text,
    unique (ingredient_id, property_key)
);

-- ── 3. 근거 자료 ──────────────────────────────────────────────────────
create table if not exists evidence_source (
    id bigserial primary key,
    source_type varchar(40) not null,
    title varchar(500),
    url varchar(1000)
);

create table if not exists ingredient_evidence (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    source_id bigint references evidence_source(id) on delete set null,
    human_evidence boolean,
    evidence_level varchar(40),
    target_score numeric(6,3),
    ingredient_specific boolean,
    summary text
);

create table if not exists ingredient_evidence_parameter (
    id bigserial primary key,
    evidence_id bigint not null references ingredient_evidence(id) on delete cascade,
    parameter_key varchar(80) not null,
    value_text text
);
create index if not exists ix_ingredient_evidence_parameter_evidence
    on ingredient_evidence_parameter(evidence_id);

-- ── 4. 효능 프로파일 ──────────────────────────────────────────────────
create table if not exists ingredient_efficacy_profile (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    target_key varchar(80) not null,
    effect_size numeric(8,4),
    confidence numeric(5,4),
    notes text
);
create index if not exists ix_ingredient_efficacy_profile_ingredient
    on ingredient_efficacy_profile(ingredient_id);

create table if not exists ingredient_efficacy_profile_condition (
    id bigserial primary key,
    profile_id bigint not null references ingredient_efficacy_profile(id) on delete cascade,
    condition_key varchar(80) not null,
    value_text text
);
create index if not exists ix_ingredient_efficacy_profile_condition_profile
    on ingredient_efficacy_profile_condition(profile_id);

create table if not exists ingredient_efficacy_profile_evidence (
    profile_id bigint not null references ingredient_efficacy_profile(id) on delete cascade,
    evidence_id bigint not null references ingredient_evidence(id) on delete cascade,
    primary key (profile_id, evidence_id)
);

-- ── 5. 제품 성분 — 특성을 컬럼에서 행으로 옮긴다 ──────────────────────
-- 🔴 여기가 이 마이그레이션의 목적이다. purity 컬럼 하나로는 "저분자 히알루론산" 을 담을 수 없다.
create table if not exists product_ingredient_property (
    id bigserial primary key,
    product_ingredient_id bigint not null references product_ingredient(id) on delete cascade,
    property_key varchar(80) not null references property_definition(property_key),
    value_text text,
    value_min numeric(14,5),
    value_max numeric(14,5),
    value_unit varchar(30),
    source varchar(40) not null default 'ADMIN',
    confidence numeric(5,4),
    notes text,
    unique (product_ingredient_id, property_key)
);

-- purity 컬럼에 있던 값을 PURITY 특성 행으로 옮긴다.
-- ⚠️ 정의부터 넣어야 한다 — property_key 가 property_definition 을 참조하므로 순서를 바꾸면 FK 위반이다.
insert into property_definition (property_key, display_name_ko, value_type, value_unit, description)
values ('PURITY', '순도', 'NUMERIC_RANGE', '%', '제품에 쓰인 해당 성분의 순도')
on conflict (property_key) do nothing;

-- ⚠️ notes 는 옮기지 않는다(위 3번). 순도 값만 특성 행으로 보낸다.
insert into product_ingredient_property (product_ingredient_id, property_key, value_min, value_max, value_unit, source)
select id, 'PURITY', purity, purity, '%', coalesce(source, 'ADMIN')
  from product_ingredient
 where purity is not null
on conflict (product_ingredient_id, property_key) do nothing;

alter table product_ingredient drop column if exists purity;

-- V1 은 inci_order 가 nullable 이고 유일성에 raw_name 을 포함한다.
-- 같은 순번에 서로 다른 원문(표기 흔들림)이 오는 경우를 허용하기 위한 것이라 그대로 맞춘다.
alter table product_ingredient alter column inci_order drop not null;
alter table product_ingredient drop constraint if exists product_ingredient_product_id_inci_order_key;
alter table product_ingredient add constraint uq_product_ingredient_row
    unique (product_id, inci_order, raw_name);

create index if not exists ix_product_ingredient_ingredient on product_ingredient(ingredient_id);

-- 🔴 products_catalog FK 를 푼다. V1 에도 없다 — 실수가 아니라 구조 때문이다.
--    성분 보완은 <b>파이프라인 중인 제품</b>(MongoDB 에만 있는)에 대해 한다. 그 제품은 아직
--    products_catalog 에 없으므로, FK 가 있으면 성분을 저장하는 순간 위반으로 실패한다.
--    products_catalog 에 올라간다 = 사용자에게 공개된다 이므로, 그 전 단계 데이터는 FK 를 걸 수 없다.
alter table product_ingredient drop constraint if exists product_ingredient_product_id_fkey;
