package com.givemeameal.recipes.adapter.persistence;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "recipe")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class RecipeEntity {
    @Id
    private UUID id;
    private String title;
    private int servings;
    private boolean published;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "recipe_requirement", joinColumns = @JoinColumn(name = "recipe_id"))
    @OrderBy("position")
    private List<RecipeRequirementRow> ingredients;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "recipe_step", joinColumns = @JoinColumn(name = "recipe_id"))
    @OrderBy("position")
    private List<RecipeStepRow> steps;
}
