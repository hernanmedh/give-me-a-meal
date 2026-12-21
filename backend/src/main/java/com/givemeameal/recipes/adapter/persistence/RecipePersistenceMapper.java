package com.givemeameal.recipes.adapter.persistence;

import com.givemeameal.recipes.application.RecipeCatalogue.Candidate;
import com.givemeameal.recipes.domain.Recipe;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
interface RecipePersistenceMapper {
    Recipe toRecipe(RecipeEntity entity);

    Recipe.Summary toSummary(RecipeEntity entity);

    @Mapping(target = "summary", source = "entity")
    @Mapping(target = "requirements", source = "ingredients")
    Candidate toCandidate(RecipeEntity entity);

    @Mapping(target = "ingredientId", source = "ingredient.id")
    @Mapping(target = "name", source = "ingredient.displayName")
    Recipe.Requirement toRequirement(RecipeRequirementRow row);

    Recipe.Step toStep(RecipeStepRow row);
}
