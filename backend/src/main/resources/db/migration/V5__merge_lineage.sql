ALTER TABLE pantry_stock ADD CONSTRAINT pantry_stock_merge_not_self
    CHECK (merged_into_id IS NULL OR merged_into_id <> id);

CREATE FUNCTION enforce_stock_retirement() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.merged_into_id IS NOT NULL THEN
            RAISE EXCEPTION USING ERRCODE = '23514', MESSAGE = 'Stock must start unmerged';
        END IF;
        RETURN NEW;
    END IF;

    IF OLD.merged_into_id IS NOT NULL THEN
        IF NEW IS DISTINCT FROM OLD THEN
            RAISE EXCEPTION USING ERRCODE = '23514', MESSAGE = 'Retired stock cannot change';
        END IF;
        RETURN NEW;
    END IF;

    IF NEW.merged_into_id IS NOT NULL THEN
        PERFORM 1 FROM pantry WHERE id = NEW.pantry_id FOR UPDATE;
        IF NOT EXISTS (
            SELECT 1 FROM pantry_stock
            WHERE pantry_id = NEW.pantry_id
              AND id = NEW.merged_into_id
              AND merged_into_id IS NULL
        ) THEN
            RAISE EXCEPTION USING ERRCODE = '23514', MESSAGE = 'Stock merge target must be unmerged';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER pantry_stock_retirement
    BEFORE INSERT OR UPDATE ON pantry_stock
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_retirement();

ALTER TABLE pantry_inventory_event
    ADD COLUMN merge_source_id UUID,
    ADD COLUMN merge_target_id UUID,
    ADD COLUMN merge_result_id UUID,
    ADD FOREIGN KEY (pantry_id, merge_source_id) REFERENCES pantry_stock (pantry_id, id),
    ADD FOREIGN KEY (pantry_id, merge_target_id) REFERENCES pantry_stock (pantry_id, id),
    ADD FOREIGN KEY (pantry_id, merge_result_id) REFERENCES pantry_stock (pantry_id, id),
    ADD CONSTRAINT pantry_inventory_event_merge_participants CHECK (
        (action = 'MERGE' AND merge_source_id IS NOT NULL AND merge_target_id IS NOT NULL
            AND merge_result_id IS NOT NULL AND original_stock_id = merge_source_id
            AND merge_source_id <> merge_target_id AND merge_target_id = merge_result_id)
        OR (action <> 'MERGE' AND merge_source_id IS NULL AND merge_target_id IS NULL AND merge_result_id IS NULL)
    );
