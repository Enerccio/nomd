-- Foods, recipes and meals users offer each other: the owner is who offers, recipientId who may accept. status is
-- PENDING, ACCEPTED or DECLINED; sourceUuid is the offered food's uuid (null for a meal), so offering it again to the same
-- user is an update of the same row. What is offered (a snapshot in JSON), the name and the message are in extendedContent.

create table food_shares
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
    recipientId     bigint       not null,
    kind            varchar(16)  not null,
    status          varchar(16)  not null,
    sourceUuid      varchar(36)
);

create table food_shares_SEQ
(
    next_val bigint
);
INSERT INTO food_shares_SEQ (next_val) VALUES (1);

create index food_shares_recipient on food_shares (recipientId, status);
create index food_shares_user on food_shares (userId, sourceUuid);

-- The uuid of another user's food a food was copied from when it was accepted: a weak link (the food may be gone), used
-- to find the copy again when that user sends an update or shares a recipe with the same food.
alter table foods add column sharedFrom varchar(36);
create index ix_foods_owner_shared_from on foods (userId, sharedFrom);
