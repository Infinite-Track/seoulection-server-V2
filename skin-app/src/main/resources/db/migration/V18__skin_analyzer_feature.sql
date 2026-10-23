-- 분석기(사진 분석 공급자)마다 "사진만으로 믿어도 되는 지표"를 데이터로 둔다(V1 V35 이식).
--
-- 전에는 PhotoAnalysisProvider enum 의 고정 목록이었다. 이 목록은 세 곳에서 쓰인다:
--   1) 비회원 사진 추천 입력에서 믿을 지표만 남기기(GuestPhotoRecommendationInputService)
--   2) 비회원 사진 응답의 trustedCategoryKeys
--   3) 문항 조회의 photoCovered — "이 문항의 지표를 지금 비회원 분석기가 사진으로 주는가". 웹·앱은 이 값으로
--      사진이 있으면 건너뛸 문항을 가른다(전에는 문항의 tier 를 손으로 맞춰야 했다).
-- 분석기를 바꾸거나 모델 검증 범위가 달라질 때 어드민에서 고친다. 호출마다 읽는다(캐시 없음). 행이 하나도 없는 분석기는
-- enum 의 고정 목록으로 떨어진다(배포 직후 안전장치).
--
-- analyzer 값은 skin.guest-analyzer 설정값과 같아야 한다(mock / ailabtools / model).
-- 회원 리포트의 provider 별 신뢰 목록(PhotoAnalysisProvider.trustedAmong)은 그대로 enum 을 쓴다 — 저장된 리포트의 꼬리표라서.

create table skin_analyzer_feature (
    analyzer    varchar(32) not null,
    feature_key varchar(64) not null references skin_score_policy (feature_key),
    primary key (analyzer, feature_key)
);

-- 현재 enum 의 목록 그대로 — 배포 직후 동작이 바뀌지 않는다. CORE 4지표(보습·피부결·유분·민감)는 설문이 원천이라 빠진다.
insert into skin_analyzer_feature (analyzer, feature_key) values
    ('ailabtools', 'pores_score'), ('ailabtools', 'blackhead_score'), ('ailabtools', 'melanin_score'),
    ('ailabtools', 'acne_score'),  ('ailabtools', 'red_spot_score'),  ('ailabtools', 'wrinkle_score'),
    ('mock', 'pores_score'), ('mock', 'blackhead_score'), ('mock', 'melanin_score'),
    ('mock', 'acne_score'),  ('mock', 'red_spot_score'),  ('mock', 'wrinkle_score'),
    ('model', 'pores_score'), ('model', 'wrinkle_score'), ('model', 'melanin_score')
on conflict do nothing;
