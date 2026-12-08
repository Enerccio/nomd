-- Nutrients a user tracks for themselves (hyaluronic acid...): code is the code their values have in food_nutrients
-- (own_ and a random part, never a code of the catalog); name, unit and the targets are in extendedContent.

create table own_nutrients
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
    code            varchar(32)  not null
);

create table own_nutrients_SEQ
(
    next_val bigint
);
INSERT INTO own_nutrients_SEQ (next_val) VALUES (1);

create index own_nutrients_user on own_nutrients (userId);
