-- 설문 점수와 사진 점수의 Good/Okay/Bad 경계를 나눈다(통합본 V2.4 3장, V1 V36 이식).
--
-- bad_boundary / good_boundary 는 사진 점수용으로 남는다(사진 분포의 P30/P70, 예: acne 0.95/1.0).
-- survey_bad_boundary / survey_good_boundary 는 설문 점수용. 설문은 5칸(0·25·50·75·100) 두 문항 평균이라 12.5 간격이고,
-- 25/75 가 "severe·moderate = Bad, mild = Okay, almost clear·clear = Good"에 해당한다. 사진 경계를 그대로 쓰면
-- 여드름처럼 사진 분포가 0.95 위에 몰린 지표에서 설문 점수가 거의 전부 Bad 가 된다.
-- null 이면 사진 경계를 쓴다(안전장치). 병합기가 점수의 원천(설문/사진)을 보고 경계를 고른다.

alter table skin_score_policy
    add column survey_bad_boundary  float(53) check (survey_bad_boundary between 0 and 1),
    add column survey_good_boundary float(53) check (survey_good_boundary between 0 and 1),
    add constraint ck_skin_score_policy_survey_boundaries
        check (survey_bad_boundary is null or survey_good_boundary is null or survey_bad_boundary <= survey_good_boundary);

update skin_score_policy set survey_bad_boundary = 0.25, survey_good_boundary = 0.75;
