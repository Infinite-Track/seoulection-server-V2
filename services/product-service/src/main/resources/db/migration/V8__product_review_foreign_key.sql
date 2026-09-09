-- Reject oversized IDs and orphan reviews instead of silently losing data.
alter table product_reviews alter column product_id type varchar(64);
alter table product_reviews drop constraint if exists product_reviews_product_id_fkey;
alter table product_reviews add constraint product_reviews_product_id_fkey
    foreign key (product_id) references products_catalog(id) on delete cascade;
