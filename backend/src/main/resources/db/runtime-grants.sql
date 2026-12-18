-- Run with psql as the schema owner after Flyway, passing -v runtime_role=your_role.
-- The runtime role must already exist and must not own the schema or tables.
GRANT USAGE ON SCHEMA public TO :runtime_role;
GRANT SELECT, INSERT ON pantry_owner, pantry, ingredient, pantry_command_receipt TO :runtime_role;
GRANT UPDATE (id) ON pantry TO :runtime_role;
GRANT SELECT ON ingredient_alias TO :runtime_role;
GRANT SELECT, INSERT, UPDATE ON pantry_stock, pantry_proposal TO :runtime_role;
GRANT SELECT, INSERT, DELETE ON pantry_proposal_item TO :runtime_role;
GRANT SELECT, INSERT ON pantry_inventory_event TO :runtime_role;
GRANT USAGE ON SEQUENCE pantry_inventory_event_sequence_seq TO :runtime_role;
GRANT UPDATE (response_body) ON pantry_command_receipt TO :runtime_role;
GRANT SELECT ON recipe, recipe_requirement, recipe_step TO :runtime_role;
