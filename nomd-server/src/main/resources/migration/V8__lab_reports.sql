-- Blood test reports: day is the ISO date the blood was taken; the time, the lab, a note and the results (a JSON
-- array: marker, value, unit, reference range) are in extendedContent.

create table lab_reports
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
    day             varchar(10)  not null
);

create table lab_reports_SEQ
(
    next_val bigint
);
INSERT INTO lab_reports_SEQ (next_val) VALUES (1);

create index lab_reports_user_day on lab_reports (userId, day);
