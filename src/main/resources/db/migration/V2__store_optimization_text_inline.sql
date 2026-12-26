-- OptimizationResult used @Lob, so these columns hold the id of a PostgreSQL large object instead of
-- the text itself. Copy the text into the row, then remove the large object it came from.
create function pg_temp.inline_large_object(value text) returns text language plpgsql as $$
declare
    lob oid;
    content text;
begin
    -- anything that is not a valid large object id is already plain text
    if value !~ '^[0-9]{1,10}$' or value::bigint > 4294967295 then
        return value;
    end if;
    lob := value::bigint::oid;
    if not exists (select 1 from pg_largeobject_metadata where oid = lob) then
        return value;
    end if;
    content := convert_from(lo_get(lob), 'UTF8');
    perform lo_unlink(lob);
    return content;
end $$;

update optimization_results
set job_description_text = pg_temp.inline_large_object(job_description_text),
    optimized_text = pg_temp.inline_large_object(optimized_text);
