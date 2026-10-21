-- 피부분석 재알림(skin.analysis.expired.v1)을 담을 수 있게 종류·이동 대상 제약을 넓힌다.
--
-- ⚠️ 제약은 고칠 수 없어 지우고 다시 만든다. 기존 값은 새 목록에도 들어 있어 기존 행이 위반되지 않는다.
-- 멱등: drop 에 if exists 를 붙여 다시 적용해도 오류가 없다(#26).
alter table notification drop constraint if exists ck_notification_type;
alter table notification
    add constraint ck_notification_type check (type in ('NEW_PRODUCTS', 'SKIN_ANALYSIS_REMINDER'));

alter table notification drop constraint if exists ck_notification_target;
alter table notification
    add constraint ck_notification_target
        check (target_type is null or target_type in ('PRODUCT_DETAIL', 'PRODUCT_LIST', 'SKIN_ANALYSIS'));
