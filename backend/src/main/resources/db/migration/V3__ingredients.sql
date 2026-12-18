CREATE TABLE ingredient (
    id UUID PRIMARY KEY,
    pantry_id UUID REFERENCES pantry (id),
    display_name TEXT NOT NULL CHECK (btrim(display_name) <> ''),
    normalized_name TEXT NOT NULL CHECK (normalized_name <> ''),
    UNIQUE NULLS NOT DISTINCT (pantry_id, normalized_name)
);

CREATE TABLE ingredient_alias (
    ingredient_id UUID NOT NULL REFERENCES ingredient (id),
    normalized_name TEXT NOT NULL CHECK (normalized_name <> ''),
    PRIMARY KEY (ingredient_id, normalized_name)
);

CREATE INDEX ingredient_alias_name_idx ON ingredient_alias (normalized_name, ingredient_id);

INSERT INTO ingredient (id, display_name, normalized_name) VALUES
    ('00000000-0000-4000-8000-000000000001', 'Chicken', 'chicken'),
    ('00000000-0000-4000-8000-000000000002', 'Turkey', 'turkey'),
    ('00000000-0000-4000-8000-000000000003', 'Avocado', 'avocado'),
    ('00000000-0000-4000-8000-000000000004', 'Apple', 'apple'),
    ('00000000-0000-4000-8000-000000000005', 'Duck', 'duck'),
    ('00000000-0000-4000-8000-000000000006', 'Spring onion', 'spring onion'),
    ('00000000-0000-4000-8000-000000000007', 'Bell pepper', 'bell pepper'),
    ('00000000-0000-4000-8000-000000000008', 'Chili pepper', 'chili pepper');

INSERT INTO ingredient_alias (ingredient_id, normalized_name) VALUES
    ('00000000-0000-4000-8000-000000000003', 'avocados'),
    ('00000000-0000-4000-8000-000000000004', 'apples'),
    ('00000000-0000-4000-8000-000000000006', 'scallion'),
    ('00000000-0000-4000-8000-000000000007', 'peppers'),
    ('00000000-0000-4000-8000-000000000008', 'peppers');
