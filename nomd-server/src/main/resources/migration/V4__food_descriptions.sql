-- The users' own descriptions of foods for the language model, one per user and food (foodUuid: the food's uuid, the
-- user's own or a shared one). The text is in extendedContent.

create table food_descriptions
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
    foodUuid        varchar(36)  not null
);

create table food_descriptions_SEQ
(
    next_val bigint
);
INSERT INTO food_descriptions_SEQ (next_val) VALUES (1);

create index food_descriptions_user_food on food_descriptions (userId, foodUuid);
