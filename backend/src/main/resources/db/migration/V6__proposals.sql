CREATE TABLE pantry_proposal (
    pantry_id UUID NOT NULL REFERENCES pantry (id),
    id UUID NOT NULL,
    state TEXT NOT NULL CHECK (state IN ('PENDING', 'CONFIRMED', 'CANCELLED', 'EXPIRED')),
    revision BIGINT NOT NULL CHECK (revision > 0),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL CHECK (updated_at >= created_at),
    expires_at TIMESTAMPTZ,
    confirmed_result TEXT,
    PRIMARY KEY (pantry_id, id),
    CHECK ((state IN ('PENDING', 'EXPIRED')) = (expires_at IS NOT NULL)),
    CHECK ((state = 'CONFIRMED') = (confirmed_result IS NOT NULL))
);

CREATE INDEX pantry_proposal_pending_expiry_idx
    ON pantry_proposal (expires_at, pantry_id, id) WHERE state = 'PENDING';

CREATE INDEX pantry_proposal_cancelled_retention_idx
    ON pantry_proposal (updated_at, pantry_id, id) WHERE state = 'CANCELLED';

CREATE TABLE pantry_proposal_item (
    pantry_id UUID NOT NULL,
    proposal_id UUID NOT NULL,
    item_id UUID NOT NULL,
    ordinal INTEGER NOT NULL CHECK (ordinal >= 0),
    operation TEXT CHECK (operation IN ('ADD', 'CONSUME', 'DISCARD')),
    ingredient_id UUID REFERENCES ingredient (id),
    ingredient_name TEXT,
    quantity NUMERIC CHECK (quantity > 0 AND quantity <= 999999999999.999 AND quantity = trunc(quantity, 3)),
    unit TEXT CHECK (unit IN ('count', 'g', 'kg', 'mL', 'L')),
    location TEXT CHECK (location IN ('PANTRY', 'REFRIGERATOR', 'FREEZER')),
    expiry_date DATE,
    stock_id UUID,
    reviewed_key JSONB,
    selection TEXT CHECK (selection IN ('AUTOMATIC', 'EXPLICIT')),
    issues JSONB NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(issues) = 'array'),
    PRIMARY KEY (pantry_id, proposal_id, item_id),
    UNIQUE (pantry_id, proposal_id, ordinal),
    FOREIGN KEY (pantry_id, proposal_id) REFERENCES pantry_proposal (pantry_id, id),
    FOREIGN KEY (pantry_id, stock_id) REFERENCES pantry_stock (pantry_id, id),
    CHECK ((stock_id IS NULL) = (reviewed_key IS NULL) AND (stock_id IS NULL) = (selection IS NULL))
);

CREATE TRIGGER pantry_proposal_item_visible_ingredient
    BEFORE INSERT OR UPDATE OF ingredient_id, pantry_id ON pantry_proposal_item
    FOR EACH ROW WHEN (NEW.ingredient_id IS NOT NULL) EXECUTE FUNCTION require_visible_ingredient();

ALTER TABLE pantry_inventory_event
    ADD COLUMN proposal_id UUID,
    ADD COLUMN proposal_item_id UUID,
    ADD FOREIGN KEY (pantry_id, proposal_id, proposal_item_id)
        REFERENCES pantry_proposal_item (pantry_id, proposal_id, item_id),
    ADD CONSTRAINT pantry_inventory_event_proposal_metadata CHECK (
        (source = 'MANUAL' AND proposal_id IS NULL AND proposal_item_id IS NULL)
        OR (source = 'NATURAL_LANGUAGE' AND proposal_id IS NOT NULL AND proposal_item_id IS NOT NULL)
    );
