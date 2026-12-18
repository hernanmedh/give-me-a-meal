package com.givemeameal.recipes.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public record Recipe(UUID id, String title, int servings, List<Requirement> ingredients, List<Step> steps) {
    public Recipe {
        if (title.isBlank() || servings < 1 || ingredients.isEmpty() || steps.isEmpty()
                || new HashSet<>(ingredients.stream().map(Requirement::ingredientId).toList()).size() != ingredients.size()
                || new HashSet<>(steps.stream().map(Step::position).toList()).size() != steps.size()) {
            throw new IllegalArgumentException("Invalid published recipe");
        }
        ingredients = List.copyOf(ingredients);
        steps = List.copyOf(steps);
    }

    public record Summary(UUID id, String title, int servings) {}

    public record Requirement(UUID ingredientId, String name, BigDecimal quantity, String unit) {
        public Requirement {
            quantity = quantity.setScale(3, RoundingMode.UNNECESSARY);
            if (name.isBlank() || quantity.signum() <= 0
                    || quantity.compareTo(new BigDecimal("999999999999.999")) > 0
                    || !Set.of("count", "g", "kg", "mL", "L").contains(unit)) {
                throw new IllegalArgumentException("Invalid recipe ingredient");
            }
        }
    }

    public record Step(int position, String instruction) {
        public Step {
            if (position < 1 || instruction.isBlank()) throw new IllegalArgumentException("Invalid recipe step");
        }
    }
}
