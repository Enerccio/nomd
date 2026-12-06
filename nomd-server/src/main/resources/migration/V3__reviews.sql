-- The language model's reviews of a week, a month or a range of days (fromDay to toDay, ISO dates). The text, the
-- user's question and the model's name are in extendedContent.

create table reviews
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
    fromDay         varchar(10)  not null,
    toDay           varchar(10)  not null,
    period          varchar(16)  not null
);

create table reviews_SEQ
(
    next_val bigint
);
INSERT INTO reviews_SEQ (next_val) VALUES (1);

create index reviews_user_days on reviews (userId, toDay, fromDay);
