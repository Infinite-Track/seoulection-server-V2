-- 성분 카탈로그 및 효능 프로필 최종 스키마
-- 운영 환경의 V11 다음에 한 번만 실행된다.

create table ingredient (
    id varchar(64) primary key,
    inci_name varchar(200) not null,
    display_name_ko varchar(100) not null,
    family varchar(80) not null,
    created_at timestamptz not null default now(),
    updated_at timestamptz not null default now()
);
create unique index uq_ingredient_inci_name on ingredient (lower(inci_name));

create table ingredient_alias (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    alias varchar(200) not null,
    alias_type varchar(40) not null default 'SYNONYM',
    unique (ingredient_id, alias)
);
create index ix_ingredient_alias_lookup on ingredient_alias (lower(alias));

create table ingredient_effect (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    target_key varchar(80) not null,
    role varchar(20) not null check (role in ('CORE', 'SUPPORT', 'LIMITED')),
    unique (ingredient_id, target_key)
);

create table property_definition (
    property_key varchar(80) primary key,
    display_name_ko varchar(100) not null,
    value_type varchar(30) not null,
    value_unit varchar(30),
    description varchar(500)
);

create table ingredient_property (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    property_key varchar(80) not null references property_definition(property_key),
    value_text text,
    value_min numeric(14,5),
    value_max numeric(14,5),
    value_unit varchar(30),
    source_id bigint,
    notes text,
    unique (ingredient_id, property_key)
);

create table evidence_source (
    id bigserial primary key,
    source_type varchar(40) not null,
    title varchar(500) not null,
    url varchar(1000),
    publisher varchar(200),
    published_at date,
    accessed_at date,
    citation text
);

create table ingredient_evidence (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    source_id bigint not null references evidence_source(id),
    human_evidence boolean not null default false,
    evidence_level varchar(30) not null,
    target_score varchar(80),
    ingredient_specific boolean not null default false,
    summary text,
    unique (ingredient_id, source_id)
);

-- 논문 원문에 적힌 연구 조건: 농도, 분자량, 순도, 제형 등
create table ingredient_evidence_parameter (
    id bigserial primary key,
    evidence_id bigint not null references ingredient_evidence(id) on delete cascade,
    parameter_key varchar(80) not null,
    value_text text,
    value_min numeric(14,5),
    value_max numeric(14,5),
    value_unit varchar(30),
    unique (evidence_id, parameter_key)
);

-- 여러 연구를 종합한 서비스용 효능 판단
create table ingredient_efficacy_profile (
    id bigserial primary key,
    ingredient_id varchar(64) not null references ingredient(id) on delete cascade,
    target_key varchar(80) not null,
    product_type varchar(80),
    concentration_min numeric(14,5),
    concentration_max numeric(14,5),
    concentration_unit varchar(30),
    onset_concentration numeric(14,5),
    irritation_concentration numeric(14,5),
    role varchar(20) not null default 'SUPPORT' check (role in ('CORE', 'SUPPORT', 'LIMITED')),
    notes text
);

-- 종합 프로필에 적용되는 조건. 연속 범위/실험값 목록을 모두 표현한다.
create table ingredient_efficacy_profile_condition (
    id bigserial primary key,
    profile_id bigint not null references ingredient_efficacy_profile(id) on delete cascade,
    parameter_key varchar(80) not null,
    value_text text,
    value_min numeric(14,5),
    value_max numeric(14,5),
    value_unit varchar(30),
    condition_mode varchar(30) not null default 'EXACT_VALUE',
    interpolation_allowed boolean not null default false,
    unique (profile_id, parameter_key)
);

-- 한 효능 프로필을 뒷받침하는 논문 목록
create table ingredient_efficacy_profile_evidence (
    profile_id bigint not null references ingredient_efficacy_profile(id) on delete cascade,
    evidence_id bigint not null references ingredient_evidence(id) on delete cascade,
    primary key (profile_id, evidence_id)
);

create table product_ingredient (
    id bigserial primary key,
    product_id varchar(64) not null,
    ingredient_id varchar(64) references ingredient(id) on delete set null,
    raw_name varchar(300) not null,
    inci_order integer,
    concentration_min numeric(14,5),
    concentration_max numeric(14,5),
    concentration_unit varchar(30),
    -- ⚠️ 이 행 전체에 대한 메모. product-service 의 V4/V5 마이그레이션에도 있는 컬럼이라
    --    여기서 빠지면 두 경로로 만든 스키마가 갈리고, seoulection-admin 의 제품 상세가
    --    "column pi.notes does not exist" 로 500 을 낸다. 지우려면 admin 쪽 SQL 부터 고칠 것.
    notes text,
    source varchar(40) not null default 'ADMIN',
    unique (product_id, inci_order, raw_name)
);

create table product_ingredient_property (
    id bigserial primary key,
    product_ingredient_id bigint not null references product_ingredient(id) on delete cascade,
    property_key varchar(80) not null references property_definition(property_key),
    value_text text,
    value_min numeric(14,5),
    value_max numeric(14,5),
    value_unit varchar(30),
    source varchar(40) not null default 'ADMIN',
    notes text,
    unique (product_ingredient_id, property_key)
);

create index ix_product_ingredient_product on product_ingredient(product_id);
create index ix_product_ingredient_ingredient on product_ingredient(ingredient_id);
create index ix_ingredient_evidence_parameter_evidence on ingredient_evidence_parameter(evidence_id);
create index ix_ingredient_efficacy_profile_ingredient on ingredient_efficacy_profile(ingredient_id);
create index ix_ingredient_efficacy_profile_condition_profile on ingredient_efficacy_profile_condition(profile_id);

insert into property_definition(property_key, display_name_ko, value_type, value_unit, description) values
 ('SOLUBILITY', '용해성', 'TEXT', null, '물·오일 용해 특성'),
 ('MOLECULAR_WEIGHT_KDA', '분자량', 'NUMBER', 'kDa', '분자량'),
 ('FORM', '형태', 'TEXT', null, '예: OLIGO'),
 ('PURITY', '순도', 'NUMBER', '%', '원료 순도'),
 ('STABILITY', '안정성', 'TEXT', null, '빛·산화·열 민감성')
on conflict (property_key) do nothing;

insert into ingredient(id, inci_name, display_name_ko, family) values
 ('00000000-0000-0000-0000-000000000101','Hyaluronic Acid','히알루론산','HYALURONAN'),
 ('00000000-0000-0000-0000-000000000102','Sodium DNA','PDRN / 소듐 DNA','NUCLEOTIDE_DERIVATIVE'),
 ('00000000-0000-0000-0000-000000000103','Panthenol','판테놀','VITAMIN_B5_DERIVATIVE'),
 ('00000000-0000-0000-0000-000000000104','Centella Asiatica','병풀','BOTANICAL_EXTRACT'),
 ('00000000-0000-0000-0000-000000000105','Retinol','레티놀','RETINOID'),
 ('00000000-0000-0000-0000-000000000106','Retinal','레티날','RETINOID'),
 ('00000000-0000-0000-0000-000000000107','Niacinamide','나이아신아마이드','VITAMIN_B3_DERIVATIVE'),
 ('00000000-0000-0000-0000-000000000108','Ascorbic Acid','비타민 C','VITAMIN_C_DERIVATIVE'),
 ('00000000-0000-0000-0000-000000000109','Collagen','콜라겐','PROTEIN'),
 ('00000000-0000-0000-0000-000000000110','Madecassoside','마데카소사이드','TRITERPENOID_DERIVATIVE'),
 ('00000000-0000-0000-0000-000000000111','Ceramide NP','세라마이드 NP','CERAMIDE'),
 ('00000000-0000-0000-0000-000000000112','Salicylic Acid','살리실산','BETA_HYDROXY_ACID'),
 ('00000000-0000-0000-0000-000000000113','Kojic Acid','코직산','PHENOLIC_COMPOUND'),
 ('00000000-0000-0000-0000-000000000114','Guaiazulene','구아이아줄렌','AZULENE_DERIVATIVE'),
 ('00000000-0000-0000-0000-000000000115','Human Oligopeptide-1','EGF','PEPTIDE_GROWTH_FACTOR'),
 ('00000000-0000-0000-0000-000000000117','Sodium Hyaluronate','히알루론산 나트륨','HYALURONAN'),
 ('00000000-0000-0000-0000-000000000118','Hydrolyzed Hyaluronic Acid','가수분해 히알루론산','HYALURONAN');

insert into ingredient_alias(ingredient_id, alias, alias_type) values
 ('00000000-0000-0000-0000-000000000101','HA','SYNONYM'), ('00000000-0000-0000-0000-000000000101','히알루론산','SYNONYM'),
 ('00000000-0000-0000-0000-000000000102','PDRN','SYNONYM'), ('00000000-0000-0000-0000-000000000102','소듐 DNA','SYNONYM'),
 ('00000000-0000-0000-0000-000000000103','D-Panthenol','SYNONYM'), ('00000000-0000-0000-0000-000000000104','Cica','SYNONYM'),
 ('00000000-0000-0000-0000-000000000105','Vitamin A','SYNONYM'), ('00000000-0000-0000-0000-000000000106','Retinaldehyde','SYNONYM'),
 ('00000000-0000-0000-0000-000000000107','Nicotinamide','SYNONYM'), ('00000000-0000-0000-0000-000000000108','Vitamin C','SYNONYM'),
 ('00000000-0000-0000-0000-000000000108','L-Ascorbic Acid','SYNONYM'), ('00000000-0000-0000-0000-000000000109','Hydrolyzed Collagen','SYNONYM'),
 ('00000000-0000-0000-0000-000000000112','BHA','SYNONYM'), ('00000000-0000-0000-0000-000000000113','Kojic','SYNONYM'),
 ('00000000-0000-0000-0000-000000000114','Azulene','SYNONYM'), ('00000000-0000-0000-0000-000000000115','EGF','SYNONYM'),
 ('00000000-0000-0000-0000-000000000115','상피세포성장인자','SYNONYM'), ('00000000-0000-0000-0000-000000000117','히알루론산 나트륨','SYNONYM'),
 ('00000000-0000-0000-0000-000000000118','Hydrolyzed HA','SYNONYM'), ('00000000-0000-0000-0000-000000000118','가수분해 히알루론산','SYNONYM');

insert into ingredient_property(ingredient_id, property_key, value_text) values
 ('00000000-0000-0000-0000-000000000101','SOLUBILITY','WATER_SOLUBLE'), ('00000000-0000-0000-0000-000000000102','SOLUBILITY','WATER_SOLUBLE'),
 ('00000000-0000-0000-0000-000000000103','SOLUBILITY','WATER_SOLUBLE'), ('00000000-0000-0000-0000-000000000105','SOLUBILITY','OIL_SOLUBLE'),
 ('00000000-0000-0000-0000-000000000107','SOLUBILITY','WATER_SOLUBLE'), ('00000000-0000-0000-0000-000000000108','STABILITY','OXIDATION_SENSITIVE'),
 ('00000000-0000-0000-0000-000000000111','SOLUBILITY','OIL_DISPERSIBLE'), ('00000000-0000-0000-0000-000000000113','STABILITY','OXIDATION_SENSITIVE'),
 ('00000000-0000-0000-0000-000000000114','SOLUBILITY','OIL_SOLUBLE'), ('00000000-0000-0000-0000-000000000115','STABILITY','PROTEIN_STABILITY_SENSITIVE'),
 ('00000000-0000-0000-0000-000000000117','SOLUBILITY','WATER_SOLUBLE'), ('00000000-0000-0000-0000-000000000118','SOLUBILITY','WATER_SOLUBLE');

-- 링크가 확인된 실제 출처만 등록한다.
insert into evidence_source(source_type, title, url, publisher, published_at, citation) values
 ('CLINICAL_TRIAL','Efficacy of cream-based novel formulations of hyaluronic acid of different molecular weights in anti-wrinkle treatment','https://pubmed.ncbi.nlm.nih.gov/22052267/','PubMed','2012-01-01','PMID: 22052267'),
 ('CLINICAL_TRIAL','Topical medium-length PDRN enhances dermal extracellular matrix repair in photodamaged skin','https://pubmed.ncbi.nlm.nih.gov/42430369/','PubMed','2026-01-01','PMID: 42430369'),
 ('CLINICAL_TRIAL','Skin moisturizing effects of panthenol-based formulations','https://pubmed.ncbi.nlm.nih.gov/21982351/','PubMed','2011-07-01','PMID: 21982351'),
 ('RCT','The Effects of a Standardized Extract of Centella asiatica on Postlaser Resurfacing Wound Healing','https://pubmed.ncbi.nlm.nih.gov/32310680/','PubMed','2020-06-01','PMID: 32310680'),
 ('RCT','Improvement of naturally aged skin with vitamin A (retinol)','https://pubmed.ncbi.nlm.nih.gov/17515510/','PubMed','2007-06-01','PMID: 17515510'),
 ('RCT','Efficacy and safety of retinaldehyde 0.1% and 0.05% creams used to treat photoaged skin','https://pubmed.ncbi.nlm.nih.gov/29663701/','PubMed','2018-06-01','PMID: 29663701'),
 ('CLINICAL_TRIAL','The effect of niacinamide on reducing cutaneous pigmentation and suppression of melanosome transfer','https://pubmed.ncbi.nlm.nih.gov/12100180/','PubMed','2002-06-01','PMID: 12100180'),
 ('RCT','A double-blind randomized trial of 5% ascorbic acid vs. 4% hydroquinone in melasma','https://pubmed.ncbi.nlm.nih.gov/15304189/','PubMed','2004-08-01','PMID: 15304189'),
 ('RCT','A daily regimen of a ceramide-dominant moisturizing cream and cleanser restores the skin permeability barrier','https://pubmed.ncbi.nlm.nih.gov/33984185/','PubMed','2021-07-01','PMID: 33984185'),
 ('CLINICAL_TRIAL','Salicylic acid peels for the treatment of acne vulgaris in Asian patients','https://pubmed.ncbi.nlm.nih.gov/14725662/','PubMed','2004-01-01','PMID: 14725662'),
 ('CLINICAL_TRIAL','Kojic Acid vis-a-vis its Combinations with Hydroquinone and Betamethasone Valerate in Melasma','https://pubmed.ncbi.nlm.nih.gov/23918998/','PubMed','2013-01-01','PMID: 23918998'),
 ('RCT','A Randomized Controlled Trial of Epidermal Growth Factor Ointment for Treating EGFR Inhibitor-Induced Skin Toxicities','https://pubmed.ncbi.nlm.nih.gov/31492766/','PubMed','2019-01-01','PMID: 31492766'),
 ('RCT','Oral Intake of Low-Molecular-Weight Collagen Peptide Improves Hydration, Elasticity, and Wrinkling in Human Skin','https://pubmed.ncbi.nlm.nih.gov/29949889/','PubMed','2018-01-01','PMID: 29949889'),
 ('RCT','Oral sodium hyaluronate improves skin hydration, barrier function and signs of aging','https://pubmed.ncbi.nlm.nih.gov/41422283/','PubMed','2025-12-20','PMID: 41422283');

-- 연구 메타데이터는 링크별로 성분 특이성·대상 지표·제형을 저장한다.
insert into ingredient_evidence(ingredient_id, source_id, human_evidence, evidence_level, target_score, ingredient_specific, summary)
select v.ingredient_id, s.id, v.human_evidence, v.level, v.target_key, v.specific, v.summary
from (values
 ('00000000-0000-0000-0000-000000000101','https://pubmed.ncbi.nlm.nih.gov/22052267/',true,'HIGH','WATER_SCORE',true,'50·130·300·800·2000 kDa 히알루론산 0.1% 크림을 60일 사용한 76명 연구.'),
 ('00000000-0000-0000-0000-000000000102','https://pubmed.ncbi.nlm.nih.gov/42430369/',true,'MODERATE','WRINKLE_SCORE',true,'PDRN-850K 0.1% 아이크림의 무작위 split-face 연구.'),
 ('00000000-0000-0000-0000-000000000103','https://pubmed.ncbi.nlm.nih.gov/21982351/',true,'MODERATE','BARRIER_SCORE',true,'0.5·1·5% 판테놀 제형을 비교한 대조 임상.'),
 ('00000000-0000-0000-0000-000000000104','https://pubmed.ncbi.nlm.nih.gov/32310680/',true,'MODERATE','RED_SPOT_SCORE',true,'표준화 병풀 추출물 젤의 레이저 후 split-face 연구.'),
 ('00000000-0000-0000-0000-000000000105','https://pubmed.ncbi.nlm.nih.gov/17515510/',true,'HIGH','WRINKLE_SCORE',true,'0.4% 레티놀 로션 24주 무작위 이중맹검 연구.'),
 ('00000000-0000-0000-0000-000000000106','https://pubmed.ncbi.nlm.nih.gov/29663701/',true,'HIGH','WRINKLE_SCORE',true,'0.05%와 0.1% 레티날 크림의 3개월 임상.'),
 ('00000000-0000-0000-0000-000000000107','https://pubmed.ncbi.nlm.nih.gov/12100180/',true,'HIGH','MELANIN_SCORE',true,'2%와 5% 나이아신아마이드 제형의 색소침착 임상.'),
 ('00000000-0000-0000-0000-000000000108','https://pubmed.ncbi.nlm.nih.gov/15304189/',true,'MODERATE','MELANIN_SCORE',true,'5% 아스코르빈산 크림의 멜라스마 비교시험.'),
 ('00000000-0000-0000-0000-000000000109','https://pubmed.ncbi.nlm.nih.gov/29949889/',true,'LIMITED','WRINKLE_SCORE',false,'경구 저분자 콜라겐 펩타이드 연구로 국소 콜라겐에 직접 전이하지 않음.'),
 ('00000000-0000-0000-0000-000000000110','https://pubmed.ncbi.nlm.nih.gov/32310680/',true,'LIMITED','SENSITIVITY_SCORE',false,'Madecassoside 단일 성분이 아닌 병풀 추출물의 간접 근거.'),
 ('00000000-0000-0000-0000-000000000111','https://pubmed.ncbi.nlm.nih.gov/33984185/',true,'MODERATE','BARRIER_SCORE',false,'Ceramide-dominant 제형 연구이며 Ceramide NP 단일 농도는 확인되지 않음.'),
 ('00000000-0000-0000-0000-000000000112','https://pubmed.ncbi.nlm.nih.gov/14725662/',true,'MODERATE','ACNE_SCORE',true,'30% 살리실산 필링의 아시아인 여드름 임상.'),
 ('00000000-0000-0000-0000-000000000113','https://pubmed.ncbi.nlm.nih.gov/23918998/',true,'MODERATE','MELANIN_SCORE',true,'1% 코직산 크림의 12주 멜라스마 연구.'),
 ('00000000-0000-0000-0000-000000000115','https://pubmed.ncbi.nlm.nih.gov/31492766/',true,'MODERATE','SENSITIVITY_SCORE',true,'EGF 연고 1 ppm과 20 ppm 비교 임상.'),
 ('00000000-0000-0000-0000-000000000117','https://pubmed.ncbi.nlm.nih.gov/41422283/',true,'LIMITED','WATER_SCORE',true,'경구 sodium hyaluronate 연구로 국소 농도 근거로 사용하지 않음.')
) v(ingredient_id,url,human_evidence,level,target_key,specific,summary)
join evidence_source s on s.url=v.url;

insert into ingredient_evidence_parameter(evidence_id, parameter_key, value_text, value_min, value_max, value_unit)
select e.id, v.key, v.text_value, v.min_value, v.max_value, v.unit
from (values
 ('00000000-0000-0000-0000-000000000101','https://pubmed.ncbi.nlm.nih.gov/22052267/','PRODUCT_FORM','CREAM',null,null,null),
 ('00000000-0000-0000-0000-000000000101','https://pubmed.ncbi.nlm.nih.gov/22052267/','STUDY_CONCENTRATION',null,0.1,0.1,'%'),
 ('00000000-0000-0000-0000-000000000101','https://pubmed.ncbi.nlm.nih.gov/22052267/','MOLECULAR_WEIGHT',null,50,2000,'kDa'),
 ('00000000-0000-0000-0000-000000000102','https://pubmed.ncbi.nlm.nih.gov/42430369/','PRODUCT_FORM','EYE_CREAM',null,null,null),
 ('00000000-0000-0000-0000-000000000102','https://pubmed.ncbi.nlm.nih.gov/42430369/','STUDY_CONCENTRATION',null,0.1,0.1,'%'),
 ('00000000-0000-0000-0000-000000000102','https://pubmed.ncbi.nlm.nih.gov/42430369/','MOLECULAR_WEIGHT','PDRN-850K',850,850,'kDa'),
 ('00000000-0000-0000-0000-000000000103','https://pubmed.ncbi.nlm.nih.gov/21982351/','STUDY_CONCENTRATION',null,0.5,5,'%'),
 ('00000000-0000-0000-0000-000000000105','https://pubmed.ncbi.nlm.nih.gov/17515510/','STUDY_CONCENTRATION',null,0.4,0.4,'%'),
 ('00000000-0000-0000-0000-000000000106','https://pubmed.ncbi.nlm.nih.gov/29663701/','STUDY_CONCENTRATION',null,0.05,0.1,'%'),
 ('00000000-0000-0000-0000-000000000107','https://pubmed.ncbi.nlm.nih.gov/12100180/','STUDY_CONCENTRATION',null,2,5,'%'),
 ('00000000-0000-0000-0000-000000000108','https://pubmed.ncbi.nlm.nih.gov/15304189/','STUDY_CONCENTRATION',null,5,5,'%'),
 ('00000000-0000-0000-0000-000000000112','https://pubmed.ncbi.nlm.nih.gov/14725662/','STUDY_CONCENTRATION',null,30,30,'%'),
 ('00000000-0000-0000-0000-000000000113','https://pubmed.ncbi.nlm.nih.gov/23918998/','STUDY_CONCENTRATION',null,1,1,'%'),
 ('00000000-0000-0000-0000-000000000115','https://pubmed.ncbi.nlm.nih.gov/31492766/','STUDY_CONCENTRATION',null,1,20,'ppm'),
 ('00000000-0000-0000-0000-000000000117','https://pubmed.ncbi.nlm.nih.gov/41422283/','ORAL_DOSE',null,60,120,'mg/day')
) v(ingredient_id,url,key,text_value,min_value,max_value,unit)
join ingredient_evidence e on e.ingredient_id=v.ingredient_id
join evidence_source s on s.id=e.source_id and s.url=v.url;

-- 연구를 종합한 서비스 효능 프로필. 농도는 연구에서 효과가 관찰된 범위이며 권장 보장값이 아니다.
insert into ingredient_efficacy_profile(ingredient_id,target_key,product_type,concentration_min,concentration_max,concentration_unit,role,notes)
select v.ingredient_id,v.target_key,v.product_type,v.cmin,v.cmax,v.unit,v.role,v.notes
from (values
 ('00000000-0000-0000-0000-000000000101','WATER_SCORE','CREAM',0.1,0.1,'%','CORE','50·130·300·800·2000 kDa가 시험됨.'),
 ('00000000-0000-0000-0000-000000000101','WRINKLE_SCORE','CREAM',0.1,0.1,'%','SUPPORT','주름 깊이 개선은 50·130 kDa에서 보고됨.'),
 ('00000000-0000-0000-0000-000000000102','WRINKLE_SCORE','EYE_CREAM',0.1,0.1,'%','SUPPORT','PDRN-850K 연구 제형.'),
 ('00000000-0000-0000-0000-000000000103','BARRIER_SCORE','TOPICAL_FORMULATION',1,5,'%','CORE','1·5%에서 TEWL 감소 관찰.'),
 ('00000000-0000-0000-0000-000000000103','WATER_SCORE','TOPICAL_FORMULATION',0.5,5,'%','SUPPORT','0.5·1·5% 비교 연구.'),
 ('00000000-0000-0000-0000-000000000104','RED_SPOT_SCORE','GEL',0.05,0.05,'%','SUPPORT','표준화 병풀 추출물의 연구 농도.'),
 ('00000000-0000-0000-0000-000000000105','WRINKLE_SCORE','LOTION',0.4,0.4,'%','CORE','24주 사람 대상 연구.'),
 ('00000000-0000-0000-0000-000000000106','WRINKLE_SCORE','CREAM',0.05,0.1,'%','CORE','0.05%와 0.1% 연구.'),
 ('00000000-0000-0000-0000-000000000107','MELANIN_SCORE','MOISTURIZER',2,5,'%','CORE','2%와 5% 연구.'),
 ('00000000-0000-0000-0000-000000000108','MELANIN_SCORE','CREAM',5,5,'%','CORE','5% 연구.'),
 ('00000000-0000-0000-0000-000000000109','WRINKLE_SCORE','ORAL',null,null,null,'LIMITED','경구 연구라 국소 농도 프로필을 만들지 않음.'),
 ('00000000-0000-0000-0000-000000000110','SENSITIVITY_SCORE','GEL',null,null,null,'LIMITED','병풀 추출물의 간접 근거.'),
 ('00000000-0000-0000-0000-000000000111','BARRIER_SCORE','CREAM_AND_CLEANSER',null,null,null,'LIMITED','단일 Ceramide NP 농도 미확인.'),
 ('00000000-0000-0000-0000-000000000112','ACNE_SCORE','CHEMICAL_PEEL',30,30,'%','CORE','필링 농도이므로 leave-on 제품에 직접 적용하지 않음.'),
 ('00000000-0000-0000-0000-000000000113','MELANIN_SCORE','CREAM',1,1,'%','CORE','1% 연구.'),
 ('00000000-0000-0000-0000-000000000115','WOUND_HEALING','OINTMENT',1,20,'ppm','SUPPORT','EGF 1·20 ppm 연구.'),
 ('00000000-0000-0000-0000-000000000117','WATER_SCORE','ORAL',null,null,null,'LIMITED','경구 연구로 국소 농도 프로필을 만들지 않음.')
) v(ingredient_id,target_key,product_type,cmin,cmax,unit,role,notes);

insert into ingredient_efficacy_profile_condition(profile_id,parameter_key,value_text,value_min,value_max,value_unit,condition_mode,interpolation_allowed)
select p.id,v.key,v.text_value,v.min_value,v.max_value,v.unit,v.mode,v.interpolate
from ingredient_efficacy_profile p
join (values
 ('00000000-0000-0000-0000-000000000101','WATER_SCORE','MOLECULAR_WEIGHT','50, 130',null,null,'kDa','DISCRETE_VALUES',false),
 ('00000000-0000-0000-0000-000000000101','WRINKLE_SCORE','MOLECULAR_WEIGHT','50, 130',null,null,'kDa','DISCRETE_VALUES',false),
 ('00000000-0000-0000-0000-000000000102','WRINKLE_SCORE','MOLECULAR_WEIGHT','PDRN-850K',850,850,'kDa','EXACT_VALUE',false)
) v(ingredient_id,target_key,key,text_value,min_value,max_value,unit,mode,interpolate)
on p.ingredient_id=v.ingredient_id and p.target_key=v.target_key;

insert into ingredient_efficacy_profile_evidence(profile_id,evidence_id)
select p.id,e.id
from ingredient_efficacy_profile p
join ingredient_evidence e on e.ingredient_id=p.ingredient_id
join evidence_source s on s.id=e.source_id
where (p.ingredient_id='00000000-0000-0000-0000-000000000101' and s.url='https://pubmed.ncbi.nlm.nih.gov/22052267/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000102' and s.url='https://pubmed.ncbi.nlm.nih.gov/42430369/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000103' and s.url='https://pubmed.ncbi.nlm.nih.gov/21982351/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000104' and s.url='https://pubmed.ncbi.nlm.nih.gov/32310680/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000105' and s.url='https://pubmed.ncbi.nlm.nih.gov/17515510/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000106' and s.url='https://pubmed.ncbi.nlm.nih.gov/29663701/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000107' and s.url='https://pubmed.ncbi.nlm.nih.gov/12100180/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000108' and s.url='https://pubmed.ncbi.nlm.nih.gov/15304189/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000109' and s.url='https://pubmed.ncbi.nlm.nih.gov/29949889/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000110' and s.url='https://pubmed.ncbi.nlm.nih.gov/32310680/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000111' and s.url='https://pubmed.ncbi.nlm.nih.gov/33984185/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000112' and s.url='https://pubmed.ncbi.nlm.nih.gov/14725662/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000113' and s.url='https://pubmed.ncbi.nlm.nih.gov/23918998/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000115' and s.url='https://pubmed.ncbi.nlm.nih.gov/31492766/')
   or (p.ingredient_id='00000000-0000-0000-0000-000000000117' and s.url='https://pubmed.ncbi.nlm.nih.gov/41422283/');

insert into ingredient_effect(ingredient_id,target_key,role)
select ingredient_id,target_key,role from ingredient_efficacy_profile;
