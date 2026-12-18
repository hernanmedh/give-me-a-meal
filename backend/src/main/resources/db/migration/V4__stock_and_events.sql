CREATE TABLE pantry_stock (
    pantry_id UUID NOT NULL REFERENCES pantry (id),
    id UUID NOT NULL,
    ingredient_id UUID NOT NULL REFERENCES ingredient (id),
    unit TEXT NOT NULL CHECK (unit IN ('count', 'g', 'kg', 'mL', 'L')),
    location TEXT CHECK (location IN ('PANTRY', 'REFRIGERATOR', 'FREEZER')),
    expiry_date DATE,
    quantity NUMERIC NOT NULL CHECK (
        quantity BETWEEN 0 AND 999999999999.999 AND quantity = trunc(quantity, 3)
    ),
    revision BIGINT NOT NULL CHECK (revision > 0),
    merged_into_id UUID,
    PRIMARY KEY (pantry_id, id),
    FOREIGN KEY (pantry_id, merged_into_id) REFERENCES pantry_stock (pantry_id, id),
    CONSTRAINT pantry_stock_retired_zero CHECK (merged_into_id IS NULL OR quantity = 0)
);

CREATE UNIQUE INDEX pantry_stock_match_key
    ON pantry_stock (pantry_id, ingredient_id, unit, location, expiry_date) NULLS NOT DISTINCT
    WHERE merged_into_id IS NULL;

CREATE FUNCTION require_visible_ingredient() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM ingredient
        WHERE id = NEW.ingredient_id AND (pantry_id IS NULL OR pantry_id = NEW.pantry_id)
    ) THEN
        RAISE EXCEPTION USING ERRCODE = '23503', MESSAGE = 'Ingredient is not visible to pantry';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER pantry_stock_visible_ingredient
    BEFORE INSERT OR UPDATE OF ingredient_id, pantry_id ON pantry_stock
    FOR EACH ROW EXECUTE FUNCTION require_visible_ingredient();

ALTER TABLE pantry ADD CONSTRAINT pantry_id_owner_key UNIQUE (id, owner_id);

CREATE TABLE pantry_inventory_event (
    pantry_id UUID NOT NULL,
    sequence BIGINT GENERATED ALWAYS AS IDENTITY,
    id UUID NOT NULL UNIQUE,
    original_stock_id UUID NOT NULL,
    operation_group_id UUID NOT NULL,
    action TEXT NOT NULL CHECK (action IN ('ADD', 'CONSUME', 'DISCARD', 'SET', 'CORRECT', 'MERGE')),
    actor_id UUID NOT NULL,
    source TEXT NOT NULL CHECK (source IN ('MANUAL', 'NATURAL_LANGUAGE')),
    occurred_at TIMESTAMPTZ NOT NULL,
    before_snapshot JSONB,
    after_snapshot JSONB NOT NULL,
    quantity_delta NUMERIC CHECK (
        abs(quantity_delta) <= 999999999999.999 AND quantity_delta = trunc(quantity_delta, 3)
    ),
    delta_unit TEXT CHECK (delta_unit IN ('count', 'g', 'kg', 'mL', 'L')),
    PRIMARY KEY (pantry_id, sequence),
    FOREIGN KEY (pantry_id, actor_id) REFERENCES pantry (id, owner_id),
    FOREIGN KEY (pantry_id, original_stock_id) REFERENCES pantry_stock (pantry_id, id)
);

CREATE INDEX pantry_inventory_event_stock_idx
    ON pantry_inventory_event (pantry_id, original_stock_id, sequence DESC);
