package com.givemeameal.recipes.application;

import com.givemeameal.recipes.domain.Recipe;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewedRecipeTest {
    @Test
    void versionBindsOnlyRecipeIdentityServingsAndExactRequirements() {
        var id = UUID.randomUUID();
        var a = new Recipe.Requirement(UUID.randomUUID(), "A", new BigDecimal("2"), "count");
        var b = new Recipe.Requirement(UUID.randomUUID(), "B", new BigDecimal("0.001"), "g");
        var version = new ReviewedRecipe(id, "Title", 2, List.of(a, b)).version();
        assertThat(new ReviewedRecipe(id, "New title", 2, List.of(b, a)).version()).isEqualTo(version);
        assertThat(new ReviewedRecipe(id, "Title", 3, List.of(a, b)).version()).isNotEqualTo(version);
        assertThat(new ReviewedRecipe(id, "Title", 2, List.of(a)).version()).isNotEqualTo(version);
        var changed = new Recipe.Requirement(b.ingredientId(), b.name(), new BigDecimal("0.002"), b.unit());
        assertThat(new ReviewedRecipe(id, "Title", 2, List.of(a, changed)).version()).isNotEqualTo(version);
    }
}
