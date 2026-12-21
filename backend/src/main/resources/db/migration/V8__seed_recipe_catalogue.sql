-- Original catalogue candidates for editorial review. The default publication state is false.
INSERT INTO recipe (id, title, servings, source_reference) VALUES
    ('20000000-0000-4000-8000-000000000001', 'Apple and avocado bowl', 2, 'Original GiveMeAMeal draft'),
    ('20000000-0000-4000-8000-000000000002', 'Bell pepper and spring onion sauté', 2, 'Original GiveMeAMeal draft'),
    ('20000000-0000-4000-8000-000000000003', 'Chicken and bell pepper skillet', 2, 'Original GiveMeAMeal draft'),
    ('20000000-0000-4000-8000-000000000004', 'Chicken with avocado and spring onion', 2, 'Original GiveMeAMeal draft'),
    ('20000000-0000-4000-8000-000000000005', 'Turkey and apple skillet', 2, 'Original GiveMeAMeal draft');

INSERT INTO recipe_requirement (recipe_id, ingredient_id, position, quantity, unit) VALUES
    ('20000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000004', 1, 1.000, 'count'),
    ('20000000-0000-4000-8000-000000000001', '00000000-0000-4000-8000-000000000003', 2, 1.000, 'count'),
    ('20000000-0000-4000-8000-000000000002', '00000000-0000-4000-8000-000000000007', 1, 2.000, 'count'),
    ('20000000-0000-4000-8000-000000000002', '00000000-0000-4000-8000-000000000006', 2, 2.000, 'count'),
    ('20000000-0000-4000-8000-000000000003', '00000000-0000-4000-8000-000000000001', 1, 500.000, 'g'),
    ('20000000-0000-4000-8000-000000000003', '00000000-0000-4000-8000-000000000007', 2, 2.000, 'count'),
    ('20000000-0000-4000-8000-000000000003', '00000000-0000-4000-8000-000000000006', 3, 2.000, 'count'),
    ('20000000-0000-4000-8000-000000000004', '00000000-0000-4000-8000-000000000001', 1, 500.000, 'g'),
    ('20000000-0000-4000-8000-000000000004', '00000000-0000-4000-8000-000000000003', 2, 2.000, 'count'),
    ('20000000-0000-4000-8000-000000000004', '00000000-0000-4000-8000-000000000006', 3, 2.000, 'count'),
    ('20000000-0000-4000-8000-000000000005', '00000000-0000-4000-8000-000000000002', 1, 400.000, 'g'),
    ('20000000-0000-4000-8000-000000000005', '00000000-0000-4000-8000-000000000004', 2, 2.000, 'count');

INSERT INTO recipe_step (recipe_id, position, instruction) VALUES
    ('20000000-0000-4000-8000-000000000001', 1, 'Dice the apple and avocado.'),
    ('20000000-0000-4000-8000-000000000001', 2, 'Toss together and divide between two bowls.'),
    ('20000000-0000-4000-8000-000000000002', 1, 'Slice the bell peppers and spring onions.'),
    ('20000000-0000-4000-8000-000000000002', 2, 'Cook in a nonstick skillet over medium heat, stirring until tender.'),
    ('20000000-0000-4000-8000-000000000003', 1, 'Dice the chicken and slice the vegetables.'),
    ('20000000-0000-4000-8000-000000000003', 2, 'Cook the chicken in a nonstick skillet until it reaches 74°C internally. Add the vegetables and cook until tender.'),
    ('20000000-0000-4000-8000-000000000004', 1, 'Cook the chicken until it reaches 74°C internally.'),
    ('20000000-0000-4000-8000-000000000004', 2, 'Dice the avocado, slice the spring onions, and serve them with the cooked chicken.'),
    ('20000000-0000-4000-8000-000000000005', 1, 'Chop the turkey and apples into bite-sized pieces.'),
    ('20000000-0000-4000-8000-000000000005', 2, 'Cook the turkey in a nonstick skillet until it reaches 74°C internally. Add the apples and cook until softened.');
