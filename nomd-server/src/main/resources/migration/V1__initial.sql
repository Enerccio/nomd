-- nomd's schema. The platform's tables (llm-vaadin-commons, platform-test-migration V1-V3) come first, nomd's own
-- after them. Until the first release this file is edited instead of adding migrations.

-- === the platform ===

CREATE TABLE users
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    fullName     clob,
    isAdmin      boolean     not null,
    login        varchar(64)
        unique,
    passwordHash clob,
    savedLogins  clob
, failedLogins int NOT NULL DEFAULT 0, lockedUntil bigint NOT NULL DEFAULT 0);

CREATE TABLE resources
(
    id           bigint      not null
        primary key,
    creation     timestamp,
    is_deleted   boolean     not null,
    modification timestamp,
    uuid         varchar(36) not null
        unique,
    hash         clob,
    mimeType     varchar(255),
    originalName clob,
    path         varchar(255),
    size         bigint      not null,
    userId       bigint
, objectId BIGINT, clazz VARCHAR(255));

CREATE TABLE settings
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    DTYPE           varchar(255),
    key             varchar(64),
    userId          bigint
, _fulltext clob);

CREATE TABLE ais
(
    id                  bigint      not null
        primary key,
    creation            timestamp,
    is_deleted          boolean     not null,
    modification        timestamp,
    uuid                varchar(36) not null
        unique,
    extendedContent     blob,
    ai_type             tinyint,
    enabledReasoning    boolean,
    jailbreak           clob,
    maxCompletionTokens integer,
    maxContext          integer,
    name                clob,
    needsJailbreak      boolean,
    reasoningEffort     varchar(255),
    userId              bigint
, _fulltext clob, shared boolean not null default false);

CREATE TABLE ais_openaicompat
(
    apiKey    clob,
    model     clob,
    modelName clob,
    uri       clob,
    id        bigint not null
        primary key
);

CREATE TABLE ais_extension
(
    extensionId varchar(255) not null,
    id          bigint       not null
        primary key
);

CREATE TABLE "protocols"
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    maxTokens       integer,
    name            clob,
    protocolType    tinyint,
    replyTokens     integer,
    userId          bigint
, _fulltext clob, shared boolean not null default false);

CREATE TABLE protocols_chatcompletion
(
    id bigint not null
        primary key
);

CREATE TABLE tags
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    value           varchar(255),
    userId          bigint
, _fulltext clob);

CREATE TABLE t2e
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    clazz           varchar(255),
    negative        boolean,
    objectId        bigint,
    userId          bigint,
    tag_id          bigint
, _fulltext clob);

CREATE TABLE "usages"
(
    id                    bigint      not null primary key,
    creation              timestamp,
    is_deleted            boolean     not null,
    modification          timestamp,
    uuid                  varchar(36) not null unique,
    userId                bigint,
    ai_id                 bigint,
    prefillTokens         bigint      not null default 0,
    generatedTokens       bigint      not null default 0,
    requests              bigint      not null default 0,
    lastUsed              timestamp,
    periodPrefillTokens   bigint      not null default 0,
    periodGeneratedTokens bigint      not null default 0
);

CREATE TABLE jobs
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    userId       bigint,
    ownerLogin   varchar(255),
    kind         varchar(64)  not null,
    label        varchar(255),
    status       varchar(16)  not null,
    startedAt    timestamp    not null,
    endedAt      timestamp,
    callCount    integer      not null default 0,
    failedCalls  integer      not null default 0
);

CREATE TABLE job_calls
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    job_id       bigint       not null REFERENCES jobs (id),
    callType     varchar(16)  not null,
    backend      varchar(255),
    model        varchar(255),
    status       varchar(16)  not null,
    startedAt    timestamp    not null,
    endedAt      timestamp,
    error        varchar(1000)
);

CREATE TABLE gpus
(
    id           bigint       not null primary key,
    creation     timestamp,
    is_deleted   boolean      not null,
    modification timestamp,
    uuid         varchar(36)  not null unique,
    name         varchar(255) not null
, used_outside boolean not null default 0);

CREATE TABLE gpu_steps
(
    id             bigint        not null primary key,
    creation       timestamp,
    is_deleted     boolean       not null,
    modification   timestamp,
    uuid           varchar(36)   not null unique,
    name           varchar(255)  not null,
    url            varchar(2000) not null,
    method         varchar(16)   not null,
    headers        clob,
    body           clob,
    timeoutSeconds integer       not null default 0,
    waitSeconds    integer       not null default 0
);

CREATE TABLE gpu_locks
(
    id            bigint       not null primary key,
    creation      timestamp,
    is_deleted    boolean      not null,
    modification  timestamp,
    uuid          varchar(36)  not null unique,
    name          varchar(255) not null,
    gpu_id        bigint       not null REFERENCES gpus (id),
    maxConcurrent integer      not null default 0
);

CREATE TABLE gpu_lock_acquire_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

CREATE TABLE gpu_lock_release_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

CREATE TABLE permissions
(
    id              bigint      not null primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    permissionType  varchar(64) not null,
    holder_id       bigint,
    granted         boolean     not null default false
);

CREATE TABLE api_keys
(
    id              bigint       not null primary key,
    creation        timestamp,
    is_deleted      boolean      not null,
    modification    timestamp,
    uuid            varchar(36)  not null unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    name            varchar(255) not null,
    keyPrefix       varchar(32)  not null unique,
    secretHash      varchar(64)  not null
);

CREATE TABLE users_SEQ
(
    next_val bigint
);

CREATE TABLE resources_SEQ
(
    next_val bigint
);

CREATE TABLE settings_SEQ
(
    next_val bigint
);

CREATE TABLE ais_SEQ
(
    next_val bigint
);

CREATE TABLE protocols_SEQ
(
    next_val bigint
);

CREATE TABLE tags_SEQ
(
    next_val bigint
);

CREATE TABLE t2e_SEQ
(
    next_val bigint
);

CREATE TABLE usages_SEQ
(
    next_val bigint
);

CREATE TABLE jobs_SEQ
(
    next_val bigint
);

CREATE TABLE job_calls_SEQ
(
    next_val bigint
);

CREATE TABLE gpus_SEQ
(
    next_val bigint
);

CREATE TABLE gpu_steps_SEQ
(
    next_val bigint
);

CREATE TABLE gpu_locks_SEQ
(
    next_val bigint
);

CREATE TABLE permissions_SEQ
(
    next_val bigint
);

CREATE TABLE api_keys_SEQ
(
    next_val bigint
);

INSERT INTO users_SEQ (next_val) VALUES (1);

INSERT INTO resources_SEQ (next_val) VALUES (1);

INSERT INTO settings_SEQ (next_val) VALUES (1);

INSERT INTO ais_SEQ (next_val) VALUES (1);

INSERT INTO protocols_SEQ (next_val) VALUES (1);

INSERT INTO tags_SEQ (next_val) VALUES (1);

INSERT INTO t2e_SEQ (next_val) VALUES (1);

INSERT INTO usages_SEQ (next_val) VALUES (1);

INSERT INTO jobs_SEQ (next_val) VALUES (1);

INSERT INTO job_calls_SEQ (next_val) VALUES (1);

INSERT INTO gpus_SEQ (next_val) VALUES (1);

INSERT INTO gpu_steps_SEQ (next_val) VALUES (1);

INSERT INTO gpu_locks_SEQ (next_val) VALUES (1);

INSERT INTO permissions_SEQ (next_val) VALUES (1);

INSERT INTO api_keys_SEQ (next_val) VALUES (1);

CREATE INDEX user_is_deleted_idx
    on users (is_deleted);

CREATE INDEX ix_resources_object ON resources (clazz, objectId);

CREATE INDEX ix_resources_user_hash ON resources (userId, hash);

CREATE INDEX ix_resources_user_list ON resources (userId, is_deleted, creation);

CREATE INDEX resource_is_deleted_ix
    on resources (is_deleted);

CREATE INDEX ix_settings_key_user ON settings (key, userId);

CREATE INDEX ai_is_deleted_idx
    on ais (is_deleted);

CREATE INDEX ai_type_idx
    on ais (ai_type);

CREATE INDEX ix_ais_shared ON ais (shared, is_deleted);

CREATE INDEX ix_ais_user ON ais (userId, is_deleted);

CREATE INDEX ix_protocols_shared ON protocols (shared, is_deleted);

CREATE INDEX ix_protocols_user ON protocols (userId, is_deleted);

CREATE INDEX protocol_is_deleted_idx ON protocols (is_deleted);

CREATE INDEX ix_tags_user ON tags (userId, is_deleted);

CREATE INDEX ix_t2e_object ON t2e (objectId, clazz, negative);

CREATE INDEX ix_t2e_tag ON t2e (tag_id, clazz, negative);

CREATE INDEX ix_usages_user ON usages (userId, is_deleted);

CREATE UNIQUE INDEX ux_usages_ai_user ON usages (ai_id, userId);

CREATE INDEX ix_jobs_started ON jobs (startedAt);

CREATE INDEX ix_jobs_user ON jobs (userId, startedAt);

CREATE INDEX ix_job_calls_job ON job_calls (job_id, startedAt);

CREATE INDEX ix_gpu_locks_gpu ON gpu_locks (gpu_id);

CREATE INDEX ix_permissions_holder ON permissions (holder_id, permissionType, is_deleted);

CREATE INDEX ix_api_keys_owner ON api_keys (userId, is_deleted);

-- The always steps of a GPU lock, in order: they run before every job of the lock, whether the GPU holds it or not (before its acquire steps
-- when it does not), for what must be made sure of each time (another program on the same server may have loaded a model of its own).
CREATE TABLE gpu_lock_always_steps
(
    lock_id  bigint  not null REFERENCES gpu_locks (id),
    step_id  bigint  not null REFERENCES gpu_steps (id),
    ordinal  integer not null,
    primary key (lock_id, ordinal)
);

-- resources is an ExtendableEntity (V33 of the first application)
ALTER TABLE resources ADD COLUMN extendedContent blob;
ALTER TABLE resources ADD COLUMN _fulltext clob;

-- The card arbiter of a GPU (gpu-control's /gpu/lease): programs that share the card take turns through it. The token is encrypted with the
-- key of the installation. A lock says what the card must hold for it: models of the llama-server routers and containers.
ALTER TABLE gpus ADD COLUMN arbiter_url varchar(2000);
ALTER TABLE gpus ADD COLUMN arbiter_token clob;
ALTER TABLE gpu_locks ADD COLUMN card_models varchar(2000);
ALTER TABLE gpu_locks ADD COLUMN card_containers varchar(2000);

-- === nomd ===

-- Foods (own: userId set; shared: userId null) and their values per 100 g (per unit for a supplement), recipes and
-- their ingredients, cookware and batches, the diary (days are ISO strings), targets, biometrics, exercise. Most data
-- is in extendedContent; the columns are what SQL queries, sorts or sums.

create table foods
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    name            varchar(255) not null,
    kind            varchar(16)  not null,
    source          varchar(32)  not null,
    sourceId        varchar(128),
    barcodes        varchar(512)
);

create table foods_SEQ
(
    next_val bigint
);
INSERT INTO foods_SEQ (next_val) VALUES (1);

create index ix_foods_owner_name on foods (userId, name);
create index ix_foods_source on foods (source, sourceId);

-- Full-text search over the foods' names and their fulltext (name, brand, aliases): an FTS5 index over the foods
-- table, kept by triggers. unicode61 without diacritics, so "sunka" finds "šunka".
create virtual table foods_fts using fts5
(
    name,
    _fulltext,
    content = 'foods',
    content_rowid = 'id',
    tokenize = 'unicode61 remove_diacritics 2'
);

create trigger foods_fts_insert after insert on foods
begin
    insert into foods_fts (rowid, name, _fulltext) values (new.id, new.name, new._fulltext);
end;

create trigger foods_fts_delete after delete on foods
begin
    insert into foods_fts (foods_fts, rowid, name, _fulltext) values ('delete', old.id, old.name, old._fulltext);
end;

create trigger foods_fts_update after update of name, _fulltext on foods
begin
    insert into foods_fts (foods_fts, rowid, name, _fulltext) values ('delete', old.id, old.name, old._fulltext);
    insert into foods_fts (rowid, name, _fulltext) values (new.id, new.name, new._fulltext);
end;

create table food_nutrients
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    food_id         bigint      not null,
    nutrient        varchar(32) not null,
    amount          double      not null
);

create table food_nutrients_SEQ
(
    next_val bigint
);
INSERT INTO food_nutrients_SEQ (next_val) VALUES (1);

create index ix_food_nutrients_food on food_nutrients (food_id, nutrient);

create table recipe_ingredients
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    recipe_id       bigint      not null,
    food_id         bigint      not null
);

create table recipe_ingredients_SEQ
(
    next_val bigint
);
INSERT INTO recipe_ingredients_SEQ (next_val) VALUES (1);

create index ix_recipe_ingredients_recipe on recipe_ingredients (recipe_id);
create index ix_recipe_ingredients_food on recipe_ingredients (food_id);

create table cookware
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    name            varchar(255) not null
);

create table cookware_SEQ
(
    next_val bigint
);
INSERT INTO cookware_SEQ (next_val) VALUES (1);

create table batches
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    recipe_id       bigint      not null,
    cookware_id     bigint,
    status          varchar(16) not null
);

create table batches_SEQ
(
    next_val bigint
);
INSERT INTO batches_SEQ (next_val) VALUES (1);

create index ix_batches_owner_status on batches (userId, status);
create index ix_batches_recipe on batches (recipe_id);

create table diary_entries
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    day             varchar(10) not null,
    food_id         bigint      not null,
    grams           double,
    factor          double      not null,
    batch_id        bigint
);

create table diary_entries_SEQ
(
    next_val bigint
);
INSERT INTO diary_entries_SEQ (next_val) VALUES (1);

create index ix_diary_entries_owner_day on diary_entries (userId, day);
create index ix_diary_entries_food on diary_entries (food_id);

create table diary_days
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    day             varchar(10) not null,
    completed       boolean     not null
);

create table diary_days_SEQ
(
    next_val bigint
);
INSERT INTO diary_days_SEQ (next_val) VALUES (1);

create index ix_diary_days_owner_day on diary_days (userId, day);

create table nutrient_targets
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    nutrient        varchar(32) not null
);

create table nutrient_targets_SEQ
(
    next_val bigint
);
INSERT INTO nutrient_targets_SEQ (next_val) VALUES (1);

create index ix_nutrient_targets_owner on nutrient_targets (userId, nutrient);

-- supplement stacks: their items, days, time and dates are extended attributes
create table supplement_stacks
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    name            varchar(255) not null
);

create table supplement_stacks_SEQ
(
    next_val bigint
);
INSERT INTO supplement_stacks_SEQ (next_val) VALUES (1);

create index ix_supplement_stacks_owner on supplement_stacks (userId);

create table biometrics
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    metric          varchar(32) not null,
    measuredAt      timestamp   not null,
    value           double      not null
);

create table biometrics_SEQ
(
    next_val bigint
);
INSERT INTO biometrics_SEQ (next_val) VALUES (1);

create index ix_biometrics_owner_metric on biometrics (userId, metric, measuredAt);

create table exercises
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    day             varchar(10) not null,
    energy          double      not null
);

create table exercises_SEQ
(
    next_val bigint
);
INSERT INTO exercises_SEQ (next_val) VALUES (1);

create index ix_exercises_owner_day on exercises (userId, day);

create table webhooks
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    name            varchar(255) not null,
    enabled         boolean     not null,
    secret          varchar(512)
);

create table webhooks_SEQ
(
    next_val bigint
);
INSERT INTO webhooks_SEQ (next_val) VALUES (1);

create index ix_webhooks_owner on webhooks (userId);

create table webhook_deliveries
(
    id              bigint      not null
        primary key,
    creation        timestamp,
    is_deleted      boolean     not null,
    modification    timestamp,
    uuid            varchar(36) not null
        unique,
    extendedContent blob,
    _fulltext       clob,
    userId          bigint,
    webhook_id      bigint      not null,
    eventId         varchar(36) not null,
    type            varchar(40) not null,
    status          varchar(16) not null,
    attempts        integer     not null,
    nextAttempt     bigint
);

create table webhook_deliveries_SEQ
(
    next_val bigint
);
INSERT INTO webhook_deliveries_SEQ (next_val) VALUES (1);

create index ix_webhook_deliveries_due on webhook_deliveries (status, nextAttempt);
create index ix_webhook_deliveries_webhook on webhook_deliveries (webhook_id);
