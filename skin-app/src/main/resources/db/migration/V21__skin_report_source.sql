-- 회원이 사진 없이 "설문만"으로 추천받은 결과도 리포트로 남긴다(V1 V39 와 같은 변경).
--
-- skin_report 는 계속 "사진으로 잰 지표"만 담는다 — 설문 점수는 저장하지 않고 조회·추천 때 최신 설문과 합친다
-- (SkinScoreCombiner). 그래서 설문만 리포트는 사진 지표가 빈 행(categories = [])이고, 합치면 설문 점수만으로
-- 모든 지표가 채워진다. source 로 둘을 구분해 화면이 "설문 기준" 리포트임을 표시한다.
-- 설문만 리포트에는 사진 분석기가 없으니 provider 를 비운다 — 사진 리포트는 여전히 provider 가 있어야 한다.
-- 설문만 리포트 뒤에 사진을 찍으면 새 리포트가 생긴다(기존 행에 사진을 채우지 않는다 — 분석 한 번 = 리포트 하나).
alter table skin_report add column source varchar(16) not null default 'PHOTO';
alter table skin_report alter column provider drop not null;
alter table skin_report add constraint ck_skin_report_source
    check (source = 'SURVEY' or (source = 'PHOTO' and provider is not null));
