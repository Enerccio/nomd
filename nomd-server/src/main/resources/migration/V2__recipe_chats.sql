-- The conversations of the recipe assistant, one per recipe (recipeKey: the recipe's uuid, or "new" for a recipe not saved
-- yet). The messages are in extendedContent.

create table recipe_chats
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
    recipeKey       varchar(64)  not null
);

create table recipe_chats_SEQ
(
    next_val bigint
);
INSERT INTO recipe_chats_SEQ (next_val) VALUES (1);

create index recipe_chats_user_key on recipe_chats (userId, recipeKey);
