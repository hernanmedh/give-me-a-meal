package com.givemeameal.recipes.adapter.persistence;

import jakarta.persistence.Embeddable;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class RecipeStepRow {
    private int position;
    private String instruction;
}
