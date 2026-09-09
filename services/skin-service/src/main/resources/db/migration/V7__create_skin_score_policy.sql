-- 선명도 한 값을 사진 비중으로 오해하던 옛 전역 정책은 폐기한다.
drop table if exists photo_quality_policy;

create table skin_score_policy (
    feature_key varchar(64) primary key,
    label varchar(64) not null,
    survey_reliability float(53) not null check (survey_reliability between 0 and 1),
    photo_reliability float(53) not null check (photo_reliability between 0 and 1),
    inconsistent_survey_factor float(53) not null check (inconsistent_survey_factor between 0 and 1),
    policy_version varchar(32) not null
);

insert into skin_score_policy
    (feature_key, label, survey_reliability, photo_reliability, inconsistent_survey_factor, policy_version)
values
    ('water_score', 'Hydration', 0.8, 0.2, 0.7, 'skin-score-v1'),
    ('oily_intensity_score', 'Oiliness', 0.8, 0.2, 0.7, 'skin-score-v1'),
    ('rough_score', 'Texture', 0.8, 0.8, 0.7, 'skin-score-v1'),
    ('pores_score', 'Pores', 0.8, 0.8, 0.7, 'skin-score-v1'),
    ('blackhead_score', 'Blackheads', 0.8, 0.8, 0.7, 'skin-score-v1'),
    ('melanin_score', 'Pigmentation', 0.8, 0.8, 0.7, 'skin-score-v1'),
    ('acne_score', 'Acne', 0.8, 0.8, 0.7, 'skin-score-v1'),
    ('red_spot_score', 'Redness', 0.8, 0.8, 0.7, 'skin-score-v1'),
    ('sensitivity_score', 'Sensitivity', 0.8, 0.8, 0.7, 'skin-score-v1'),
    ('wrinkle_score', 'Wrinkles', 0.8, 0.8, 0.7, 'skin-score-v1');
