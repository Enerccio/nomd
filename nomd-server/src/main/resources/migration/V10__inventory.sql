-- The inventory: what is at home. A lot (stock_items) is food bought together with one date, in one place, its amount in
-- packages, grams or pieces (or a staple without an amount); what is left is the sum of its moves (stock_moves: bought,
-- eaten, thrown away, opened, moved, corrected), those of a deleted diary entry not counted. Bought food waits in the
-- place with waiting = true. A shopping trip collects what is scanned in the shop until it is done. untilDay is an ISO
-- date (use by, best before or estimated: dateKind); the rest (package size, opened, bought, photos, the language
-- model's reading of them) is in extendedContent.

create table stock_places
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
    kind            varchar(16),
    waiting         boolean      not null,
    position        integer      not null
);

create table stock_places_SEQ
(
    next_val bigint
);
INSERT INTO stock_places_SEQ (next_val) VALUES (1);

create index ix_stock_places_owner on stock_places (userId);

create table shopping_trips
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
    status          varchar(16)  not null
);

create table shopping_trips_SEQ
(
    next_val bigint
);
INSERT INTO shopping_trips_SEQ (next_val) VALUES (1);

create index ix_shopping_trips_owner on shopping_trips (userId, status);

create table stock_items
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
    place_id        bigint,
    trip_id         bigint,
    unit            varchar(16)  not null,
    status          varchar(16)  not null,
    barcode         varchar(32),
    untilDay        varchar(10),
    dateKind        varchar(16)
);

create table stock_items_SEQ
(
    next_val bigint
);
INSERT INTO stock_items_SEQ (next_val) VALUES (1);

create index ix_stock_items_owner on stock_items (userId, status);
create index ix_stock_items_food on stock_items (food_id);
create index ix_stock_items_place on stock_items (place_id);
create index ix_stock_items_trip on stock_items (trip_id);

create table stock_moves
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
    item_id         bigint       not null,
    entry_id        bigint,
    kind            varchar(16)  not null,
    amount          double       not null,
    day             varchar(10)  not null,
    clientKey       varchar(64)
);

create table stock_moves_SEQ
(
    next_val bigint
);
INSERT INTO stock_moves_SEQ (next_val) VALUES (1);

create index ix_stock_moves_item on stock_moves (item_id);
create index ix_stock_moves_entry on stock_moves (entry_id);
create index ix_stock_moves_owner on stock_moves (userId, kind, day);
-- a scan sent again by a phone that got no answer is the same scan
create unique index ux_stock_moves_key on stock_moves (userId, clientKey);
