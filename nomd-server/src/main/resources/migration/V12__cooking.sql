-- Cooking: a recipe made (cookings), so much of it on a day, and what that took off the inventory: its moves (kind COOKED,
-- and the packages opened for it) carry cooking_id and count only while the cooking is not deleted, so taking it back puts
-- everything back. batch_id is the storage the cooked food went into. The recipe's share, what went into the storage and
-- what was taken from the storage of other recipes are in extendedContent. clientKey: a cooking sent again by a phone that
-- got no answer is the same one.

create table cookings
(
    id              bigint       not null
        primary key,
    creation        timestamp,
    is_deleted      boolean      not null,
    modification    timestamp,
    uuid            varchar(36)  not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    recipe_id       bigint,
    batch_id        bigint,
    day             varchar(10)  not null,
    clientKey       varchar(64)
);

create table cookings_SEQ
(
    next_val bigint
);
INSERT INTO cookings_SEQ (next_val) VALUES (1);

create index ix_cookings_owner on cookings (userId, day);
create index ix_cookings_recipe on cookings (recipe_id);
create index ix_cookings_batch on cookings (batch_id);
create unique index ux_cookings_key on cookings (userId, clientKey);

alter table stock_moves add column cooking_id bigint;
create index ix_stock_moves_cooking on stock_moves (cooking_id);
