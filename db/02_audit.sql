-- Bright Path Tutoring Centre: who changed what, and when.
-- Run after 01_schema.sql.
--
-- The application says who is acting at the start of each transaction:
--     SELECT set_config('brightpath.staff_id', '<staff id>', true);
-- A change made without it (for example by a DBA in psql) is still recorded, under the
-- database user's name.

SET search_path = brightpath, public;

-- No index beyond the primary key: the audit trail is read rarely (disputes), and at this size
-- no query would measurably benefit.
CREATE TABLE change_record (
    change_id  bigint      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    table_name text        NOT NULL,
    action     text        NOT NULL CHECK (action IN ('INSERT', 'UPDATE', 'DELETE')),
    row_key    jsonb       NOT NULL,
    old_values jsonb,
    new_values jsonb,
    changed_by text        NOT NULL,
    changed_at timestamptz NOT NULL DEFAULT now()
);

-- Returns "staff:<id>" when the application named a real staff member, otherwise "db:<user>".
CREATE FUNCTION current_actor() RETURNS text
LANGUAGE plpgsql STABLE SET search_path = brightpath, pg_temp AS $$
DECLARE
    staff_setting text := nullif(current_setting('brightpath.staff_id', true), '');
BEGIN
    IF staff_setting IS NULL THEN
        RETURN 'db:' || session_user;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM staff WHERE staff_id::text = staff_setting) THEN
        RAISE EXCEPTION 'brightpath.staff_id is "%", which is not a known staff member', staff_setting
            USING ERRCODE = 'foreign_key_violation';
    END IF;
    RETURN 'staff:' || staff_setting;
END;
$$;

-- Trigger arguments name the key columns of the audited table.
CREATE FUNCTION record_change() RETURNS trigger
LANGUAGE plpgsql SET search_path = brightpath, pg_temp AS $$
DECLARE
    old_row    jsonb := CASE WHEN TG_OP IN ('UPDATE', 'DELETE') THEN to_jsonb(OLD) END;
    new_row    jsonb := CASE WHEN TG_OP IN ('INSERT', 'UPDATE') THEN to_jsonb(NEW) END;
    key_source jsonb := coalesce(new_row, old_row);
    row_key    jsonb := '{}';
    key_column text;
BEGIN
    IF TG_OP = 'UPDATE' AND old_row = new_row THEN
        RETURN NULL;
    END IF;
    FOREACH key_column IN ARRAY TG_ARGV LOOP
        row_key := row_key || jsonb_build_object(key_column, key_source -> key_column);
    END LOOP;
    INSERT INTO change_record (table_name, action, row_key, old_values, new_values, changed_by)
    VALUES (TG_TABLE_NAME, TG_OP, row_key, old_row, new_row, current_actor());
    RETURN NULL;
END;
$$;

CREATE TRIGGER session_changes
    AFTER INSERT OR UPDATE OR DELETE ON session
    FOR EACH ROW EXECUTE FUNCTION record_change('session_id');

CREATE TRIGGER session_participant_changes
    AFTER INSERT OR UPDATE OR DELETE ON session_participant
    FOR EACH ROW EXECUTE FUNCTION record_change('session_id', 'student_id');

-- Students too: a name or guardian change must be traceable when a family queries a bill.
CREATE TRIGGER student_changes
    AFTER INSERT OR UPDATE OR DELETE ON student
    FOR EACH ROW EXECUTE FUNCTION record_change('student_id');

-- History tables are append-only: a rate correction or an audit entry is a new row, never an edit.
CREATE FUNCTION refuse_history_change() RETURNS trigger
LANGUAGE plpgsql SET search_path = brightpath, pg_temp AS $$
BEGIN
    RAISE EXCEPTION '% is append-only history: add a new row instead of changing or removing one',
        TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation', TABLE = TG_TABLE_NAME;
END;
$$;

CREATE TRIGGER student_rate_append_only
    BEFORE UPDATE OR DELETE ON student_rate
    FOR EACH ROW EXECUTE FUNCTION refuse_history_change();

CREATE TRIGGER student_rate_no_truncate
    BEFORE TRUNCATE ON student_rate
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_history_change();

CREATE TRIGGER change_record_append_only
    BEFORE UPDATE OR DELETE ON change_record
    FOR EACH ROW EXECUTE FUNCTION refuse_history_change();

CREATE TRIGGER change_record_no_truncate
    BEFORE TRUNCATE ON change_record
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_history_change();
