-- Restore V1 research fields. Preserve V2-only notes/effect_size/confidence data.
-- Constraints deliberately fail for incompatible existing data; do not truncate or discard it.
alter table ingredient alter column inci_name type varchar(200);
alter table ingredient alter column display_name_ko type varchar(100);
alter table ingredient alter column family type varchar(80);

alter table evidence_source add column if not exists publisher varchar(200);
alter table evidence_source add column if not exists published_at date;
alter table evidence_source add column if not exists accessed_at date;
alter table evidence_source add column if not exists citation text;
alter table evidence_source alter column title set not null;

alter table ingredient_evidence alter column target_score type varchar(80) using target_score::text;
alter table ingredient_evidence alter column source_id set not null;
alter table ingredient_evidence alter column human_evidence set default false;
update ingredient_evidence set human_evidence = false where human_evidence is null;
alter table ingredient_evidence alter column human_evidence set not null;
alter table ingredient_evidence alter column ingredient_specific set default false;
update ingredient_evidence set ingredient_specific = false where ingredient_specific is null;
alter table ingredient_evidence alter column ingredient_specific set not null;
alter table ingredient_evidence alter column evidence_level type varchar(30);
alter table ingredient_evidence alter column evidence_level set not null;
alter table ingredient_evidence drop constraint if exists ingredient_evidence_source_id_fkey;
alter table ingredient_evidence add constraint ingredient_evidence_source_id_fkey
    foreign key (source_id) references evidence_source(id);
create unique index if not exists uq_ingredient_evidence_source on ingredient_evidence(ingredient_id, source_id);

alter table ingredient_evidence_parameter add column if not exists value_min numeric(14,5);
alter table ingredient_evidence_parameter add column if not exists value_max numeric(14,5);
alter table ingredient_evidence_parameter add column if not exists value_unit varchar(30);
create unique index if not exists uq_ingredient_evidence_parameter on ingredient_evidence_parameter(evidence_id, parameter_key);

alter table ingredient_efficacy_profile add column if not exists product_type varchar(80);
alter table ingredient_efficacy_profile add column if not exists concentration_min numeric(14,5);
alter table ingredient_efficacy_profile add column if not exists concentration_max numeric(14,5);
alter table ingredient_efficacy_profile add column if not exists concentration_unit varchar(30);
alter table ingredient_efficacy_profile add column if not exists onset_concentration numeric(14,5);
alter table ingredient_efficacy_profile add column if not exists irritation_concentration numeric(14,5);
alter table ingredient_efficacy_profile add column if not exists role varchar(20) not null default 'SUPPORT'
    check (role in ('CORE', 'SUPPORT', 'LIMITED'));

do $$
begin
    if exists (select 1 from information_schema.columns where table_schema=current_schema()
        and table_name='ingredient_efficacy_profile_condition' and column_name='condition_key') then
        alter table ingredient_efficacy_profile_condition rename column condition_key to parameter_key;
    end if;
end $$;
alter table ingredient_efficacy_profile_condition add column if not exists value_min numeric(14,5);
alter table ingredient_efficacy_profile_condition add column if not exists value_max numeric(14,5);
alter table ingredient_efficacy_profile_condition add column if not exists value_unit varchar(30);
alter table ingredient_efficacy_profile_condition add column if not exists condition_mode varchar(30) not null default 'EXACT_VALUE';
alter table ingredient_efficacy_profile_condition add column if not exists interpolation_allowed boolean not null default false;
create unique index if not exists uq_ingredient_profile_condition on ingredient_efficacy_profile_condition(profile_id, parameter_key);

insert into property_definition(property_key, display_name_ko, value_type, value_unit, description) values
 ('SOLUBILITY','용해성','TEXT',null,'물·오일 용해 특성'),
 ('MOLECULAR_WEIGHT_KDA','분자량','NUMBER','kDa','분자량'),
 ('FORM','형태','TEXT',null,'예: OLIGO'),
 ('PURITY','순도','NUMBER','%','원료 순도'),
 ('STABILITY','안정성','TEXT',null,'빛·산화·열 민감성')
on conflict (property_key) do nothing;
update property_definition set value_type='NUMBER' where property_key='PURITY' and value_type='NUMERIC_RANGE';
