package com.givemeameal.recipes.adapter.persistence;

import com.givemeameal.ingredients.adapter.persistence.IngredientReferenceEntity;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class RecipeRequirementRow {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ingredient_id")
    private IngredientReferenceEntity ingredient;
    private int position;
    private BigDecimal quantity;
    private String unit;
}
