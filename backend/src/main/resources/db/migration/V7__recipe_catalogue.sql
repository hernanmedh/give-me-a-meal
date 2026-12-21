CREATE TABLE recipe (
    id UUID PRIMARY KEY,
    title TEXT NOT NULL CHECK (btrim(title) <> ''),
    servings INTEGER NOT NULL CHECK (servings > 0),
    source_reference TEXT NOT NULL CHECK (btrim(source_reference) <> ''),
    permission_reference TEXT,
    published BOOLEAN NOT NULL DEFAULT false,
    CHECK (NOT published OR nullif(btrim(permission_reference), '') IS NOT NULL)
);

CREATE TABLE recipe_requirement (
    recipe_id UUID NOT NULL REFERENCES recipe (id),
    ingredient_id UUID NOT NULL REFERENCES ingredient (id),
    position INTEGER NOT NULL CHECK (position > 0),
    quantity NUMERIC NOT NULL CHECK (
        quantity > 0 AND quantity <= 999999999999.999 AND quantity = trunc(quantity, 3)
    ),
    unit TEXT NOT NULL CHECK (unit IN ('count', 'g', 'kg', 'mL', 'L')),
    PRIMARY KEY (recipe_id, ingredient_id),
    UNIQUE (recipe_id, position)
);

CREATE TABLE recipe_step (
    recipe_id UUID NOT NULL REFERENCES recipe (id),
    position INTEGER NOT NULL CHECK (position > 0),
    instruction TEXT NOT NULL CHECK (btrim(instruction) <> ''),
    PRIMARY KEY (recipe_id, position)
);

CREATE FUNCTION require_shared_recipe_ingredient() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM ingredient WHERE id = NEW.ingredient_id AND pantry_id IS NULL) THEN
        RAISE EXCEPTION 'Recipe ingredient must be shared' USING ERRCODE = '23503';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER recipe_requirement_shared_ingredient
    BEFORE INSERT OR UPDATE OF ingredient_id ON recipe_requirement
    FOR EACH ROW EXECUTE FUNCTION require_shared_recipe_ingredient();
