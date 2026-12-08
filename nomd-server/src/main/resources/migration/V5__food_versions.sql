-- A user's own version of a shared food (a database's food they edited for themselves): basedOn is the shared food's
-- uuid. The version takes the original's place for its user (search, barcode, logging).
alter table foods add column basedOn varchar(36);
create index ix_foods_owner_based_on on foods (userId, basedOn);

-- A supplement's values as they were when the entry was logged (JSON: nutrient code to amount per 100 g or per unit),
-- so a later change of the supplement leaves the past days alone. The day sums take these instead of the food's.
alter table diary_entries add column keptValues clob;
