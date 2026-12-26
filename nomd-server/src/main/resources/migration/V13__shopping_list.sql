-- Planned recipes (planned_recipes): so much of a recipe to be cooked on a day, or some day (day null); open while no cooking
-- that counts is linked (cooking_id), so a cooking taken back opens the plan again. What a plan reserves is computed, never
-- stored. The shopping list (shopping_items): one list of each user, what they typed (origin HAND), took over from what ran
-- out (RAN_OUT) and what planned recipes lack (PLAN), which follows the plans until the user changes it. The words, the amount,
-- the plans a row is for and what ticked it are in extendedContent. clientKey: a request sent again by a phone that got no
-- answer is the same one.

create table planned_recipes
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
    recipe_id       bigint       not null,
    cooking_id      bigint,
    day             varchar(10),
    clientKey       varchar(64)
);

create table planned_recipes_SEQ
(
    next_val bigint
);
INSERT INTO planned_recipes_SEQ (next_val) VALUES (1);

create index ix_planned_recipes_owner on planned_recipes (userId, day);
create index ix_planned_recipes_recipe on planned_recipes (recipe_id);
create index ix_planned_recipes_cooking on planned_recipes (cooking_id);
create unique index ux_planned_recipes_key on planned_recipes (userId, clientKey);

create table shopping_items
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
    food_id         bigint,
    status          varchar(16)  not null,
    origin          varchar(16)  not null,
    clientKey       varchar(64)
);

create table shopping_items_SEQ
(
    next_val bigint
);
INSERT INTO shopping_items_SEQ (next_val) VALUES (1);

create index ix_shopping_items_owner on shopping_items (userId, status);
create index ix_shopping_items_food on shopping_items (food_id);
create unique index ux_shopping_items_key on shopping_items (userId, clientKey);
