-- "배치"는 상품 ~5개를 묶어 하나의 피드백을 받기 위한 그룹이었다. 배치 단위 피드백을 없애면서
-- 그 묶음도 존재 이유가 사라졌고, 오히려 버그의 근원이었다: 추천 엔진을 부르기 전에 batch_id를
-- 미리 발급해두고, 엔진이 상품을 0개 돌려주면 배치 row를 저장하지 않으면서도 그 id는 그대로
-- 응답에 실어 보냈다 — 이후 그 id로 하는 모든 조회(상세, 피드백)가 404였다.
-- recommendation_item을 유저에게 추천된 상품 하나하나를 나타내는 최상위 row로 승격시키고,
-- 배치가 갖고 있던 소유 정보(user_id/skin_report_id/recommended_at/algorithm_version)를
-- 옮긴다. row는 실제로 추천된 상품에만 생기므로, 유령 id를 발급할 방법 자체가 없어진다.
-- 추천 피드백 기능은 배치가 아니라 상품 단위로 다시 설계될 예정이라 지금은 테이블째 없앤다.

alter table recommendation_item
    add column if not exists user_id bigint,
    add column if not exists skin_report_id bigint,
    add column if not exists recommended_at timestamp(6) with time zone,
    add column if not exists algorithm_version varchar(255);

update recommendation_item ri
set user_id = rb.user_id,
    skin_report_id = rb.skin_report_id,
    recommended_at = rb.recommended_at,
    algorithm_version = rb.algorithm_version
from recommendation_batch rb
where ri.batch_id = rb.batch_id
  and ri.user_id is null;

alter table recommendation_item
    alter column user_id set not null,
    alter column skin_report_id set not null,
    alter column recommended_at set not null,
    alter column algorithm_version set not null;

do $$
begin
    if exists (
        select 1 from pg_constraint where conname = 'fk_recommendation_item_batch'
    ) then
        alter table recommendation_item drop constraint fk_recommendation_item_batch;
    end if;
end $$;

alter table recommendation_item drop constraint if exists uk_recommendation_item_batch_product;
drop index if exists idx_recommendation_item_batch_rank;

alter table recommendation_item drop column if exists batch_id;

create index if not exists idx_recommendation_item_user_cursor
    on recommendation_item (user_id, recommended_at, id);

drop table if exists recommendation_batch_feedback;
drop table if exists recommendation_batch;
