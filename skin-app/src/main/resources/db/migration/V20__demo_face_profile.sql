-- 데모 얼굴(통합본 V2.4 · /start 진입 흐름, V1 V37 이식). 광고 유입 비회원이 사진을 찍기 전에 "비슷한 상태의 얼굴"을 골라
-- 체험용 추천을 먼저 받게 한다. 얼굴마다 지표 10개 점수(0~1, 높을수록 좋음)를 어드민이 정한다.
--
-- * 점수는 사진 분석이 아니라 운영자가 정한 예시값이다. 응답에 source = DEMO 를 실어 화면이
--   "AI 예시 얼굴을 기반으로 한 체험용 추천입니다. 내 피부 분석 결과가 아닙니다"를 띄운다.
-- * 복수 선택이면 지표마다 선택한 얼굴들 중 최솟값을 쓴다 — "주름 + 건조"를 고르면 둘 다 고민으로 잡힌다.
-- * feature_key 는 skin_score_policy FK 라 오타가 못 들어간다. 얼굴마다 지표 10개 행을 둔다(빠진 지표는 0.75 로 본다).
-- * image_url 은 웹 정적 경로(/demo-faces/*.jpg). AI 생성 이미지이며 진단 기준이 아니다.

create table demo_face_profile (
    code        varchar(32) primary key,
    label       varchar(64) not null,
    image_url   varchar(512) not null,
    sort_order  integer not null default 0,
    active      boolean not null default true
);

create table demo_face_profile_score (
    code        varchar(32) not null references demo_face_profile (code) on delete cascade,
    feature_key varchar(64) not null references skin_score_policy (feature_key),
    score       float(53) not null check (score between 0 and 1),
    primary key (code, feature_key)
);

insert into demo_face_profile (code, label, image_url, sort_order) values
    ('DEMO_WRINKLES',          'Fine lines & wrinkles', '/demo-faces/wrinkles.jpg',          1),
    ('DEMO_DRYNESS',           'Dry, flaky skin',       '/demo-faces/dryness.jpg',           2),
    ('DEMO_ACNE',              'Breakouts',             '/demo-faces/acne.jpg',              3),
    ('DEMO_ROUGH_TEXTURE',     'Rough, uneven texture', '/demo-faces/rough-texture.jpg',     4),
    ('DEMO_PORES',             'Enlarged pores',        '/demo-faces/enlarged-pores.jpg',    5),
    ('DEMO_HYPERPIGMENTATION', 'Dark spots',            '/demo-faces/hyperpigmentation.jpg', 6);

-- 기본값: 모든 지표 0.75(Good 경계), 그 얼굴의 고민 지표만 0.2(Bad). 가까운 지표는 0.5(Okay)로 살짝 낮춘다.
insert into demo_face_profile_score (code, feature_key, score)
select p.code, s.feature_key, 0.75
from demo_face_profile p cross join skin_score_policy s;

update demo_face_profile_score set score = 0.2 where (code, feature_key) in (
    ('DEMO_WRINKLES', 'wrinkle_score'), ('DEMO_DRYNESS', 'water_score'), ('DEMO_ACNE', 'acne_score'),
    ('DEMO_ROUGH_TEXTURE', 'rough_score'), ('DEMO_PORES', 'pores_score'), ('DEMO_HYPERPIGMENTATION', 'melanin_score'));
update demo_face_profile_score set score = 0.5 where (code, feature_key) in (
    ('DEMO_DRYNESS', 'rough_score'), ('DEMO_ACNE', 'blackhead_score'), ('DEMO_ACNE', 'red_spot_score'),
    ('DEMO_ROUGH_TEXTURE', 'water_score'), ('DEMO_PORES', 'blackhead_score'), ('DEMO_PORES', 'oily_intensity_score'));
