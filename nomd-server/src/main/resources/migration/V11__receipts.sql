-- Receipts: what a shop's receipt says, read by the language model from photos or a PDF, waiting to be confirmed (status),
-- then the record of what was bought. day is the ISO date printed on it; the shop, the time, the total, the lines and the
-- files (resources) are in extendedContent. clientKey: a receipt sent again by a phone that got no answer is the same one.
-- Stock links: the food a shop's printed text means (kind RECEIPT; shop and text in their normalized form), learnt when a
-- receipt is confirmed; the text as printed and the package size are in extendedContent.

create table receipts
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
    trip_id         bigint,
    status          varchar(16)  not null,
    day             varchar(10),
    clientKey       varchar(64)
);

create table receipts_SEQ
(
    next_val bigint
);
INSERT INTO receipts_SEQ (next_val) VALUES (1);

create index ix_receipts_owner on receipts (userId, status);
create index ix_receipts_day on receipts (userId, day);
create index ix_receipts_trip on receipts (trip_id);
create unique index ux_receipts_key on receipts (userId, clientKey);

create table stock_links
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
    food_id         bigint       not null,
    kind            varchar(16)  not null,
    shop            varchar(64)  not null,
    text            varchar(128) not null
);

create table stock_links_SEQ
(
    next_val bigint
);
INSERT INTO stock_links_SEQ (next_val) VALUES (1);

create index ix_stock_links_owner on stock_links (userId, kind, shop, text);
create index ix_stock_links_food on stock_links (food_id);
