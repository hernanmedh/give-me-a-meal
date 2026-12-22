ALTER TABLE pantry_inventory_event
    DROP CONSTRAINT pantry_inventory_event_source_check,
    DROP CONSTRAINT pantry_inventory_event_proposal_metadata,
    ADD COLUMN recipe_id UUID,
    ADD COLUMN recipe_title TEXT,
    ADD CONSTRAINT pantry_inventory_event_source_check
        CHECK (source IN ('MANUAL', 'NATURAL_LANGUAGE', 'RECIPE_COOKING')),
    ADD CONSTRAINT pantry_inventory_event_proposal_metadata CHECK (
        (source IN ('MANUAL', 'RECIPE_COOKING') AND proposal_id IS NULL AND proposal_item_id IS NULL)
        OR (source = 'NATURAL_LANGUAGE' AND proposal_id IS NOT NULL AND proposal_item_id IS NOT NULL)
    ),
    ADD CONSTRAINT pantry_inventory_event_recipe_metadata_check CHECK (
        (source = 'RECIPE_COOKING' AND action = 'CONSUME'
            AND recipe_id IS NOT NULL AND recipe_title IS NOT NULL AND btrim(recipe_title) <> '')
        OR (source <> 'RECIPE_COOKING' AND recipe_id IS NULL AND recipe_title IS NULL)
    );
