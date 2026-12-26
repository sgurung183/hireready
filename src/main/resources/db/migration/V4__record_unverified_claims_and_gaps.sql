-- One entry per line. Empty for results saved before these checks existed.
alter table optimization_results add column unverified_claims text not null default '';
alter table optimization_results add column missing_requirements text not null default '';
