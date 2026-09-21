-- v1 단일 원천 및 고정 판정 경계.
-- CORE(수분/유분/거칠기/민감도)는 설문 100%이며 두 번째 선택지(33점)까지 BAD,
-- 가장 건강한 응답 조합(100점)부터 GOOD이다.
-- 나머지 지표는 사진 100%이며 피쳐분포.json의 사진 P30/P70을 사용한다.
alter table skin_score_policy
    add column bad_boundary float(53) not null default 0.30,
    add column good_boundary float(53) not null default 0.70;

update skin_score_policy set survey_reliability = 1.0, photo_reliability = 0.0,
    bad_boundary = 0.330, good_boundary = 1.000 where feature_key = 'water_score';
update skin_score_policy set survey_reliability = 1.0, photo_reliability = 0.0,
    bad_boundary = 0.330, good_boundary = 1.000 where feature_key = 'oily_intensity_score';
update skin_score_policy set survey_reliability = 1.0, photo_reliability = 0.0,
    bad_boundary = 0.330, good_boundary = 1.000 where feature_key = 'rough_score';
update skin_score_policy set survey_reliability = 1.0, photo_reliability = 0.0,
    bad_boundary = 0.330, good_boundary = 1.000 where feature_key = 'sensitivity_score';

update skin_score_policy set survey_reliability = 0.0, photo_reliability = 1.0,
    bad_boundary = 0.740, good_boundary = 0.890 where feature_key = 'pores_score';
update skin_score_policy set survey_reliability = 0.0, photo_reliability = 1.0,
    bad_boundary = 0.830, good_boundary = 0.940 where feature_key = 'blackhead_score';
update skin_score_policy set survey_reliability = 0.0, photo_reliability = 1.0,
    bad_boundary = 0.800, good_boundary = 0.930 where feature_key = 'melanin_score';
update skin_score_policy set survey_reliability = 0.0, photo_reliability = 1.0,
    bad_boundary = 0.950, good_boundary = 1.000 where feature_key = 'acne_score';
update skin_score_policy set survey_reliability = 0.0, photo_reliability = 1.0,
    bad_boundary = 0.780, good_boundary = 0.970 where feature_key = 'red_spot_score';
update skin_score_policy set survey_reliability = 0.0, photo_reliability = 1.0,
    bad_boundary = 0.670, good_boundary = 0.840 where feature_key = 'wrinkle_score';
