package com.givemeameal.recipes.application;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.recipes.domain.Recipe;
import com.givemeameal.recipes.domain.RecipeAvailability;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class BrowseRecipes {
    private final RecipeCatalogue catalogue;
    private final CompareRecipeAvailability comparison;

    public BrowseRecipes(RecipeCatalogue catalogue, CompareRecipeAvailability comparison) {
        this.catalogue = catalogue;
        this.comparison = comparison;
    }

    public List<Item> list(AuthenticatedActor actor) {
        var candidates = catalogue.listPublished();
        var ids = candidates.stream().flatMap(candidate -> candidate.requirements().stream())
                .map(Recipe.Requirement::ingredientId).distinct().toList();
        List<RecipeAvailability.StockAmount> stock;
        try {
            stock = comparison.stock(actor, ids);
        } catch (CompareRecipeAvailability.PantryUnavailable unavailable) {
            return candidates.stream().map(candidate -> new Item(candidate.summary(), null)).toList();
        }
        return candidates.stream().map(candidate -> new Item(candidate.summary(),
                        !candidate.requirements().isEmpty() && RecipeAvailability.compare(candidate.requirements(), stock)
                                .stream().allMatch(item -> item.status() == RecipeAvailability.Status.AVAILABLE)))
                .sorted(Comparator.comparing(Item::canMake).reversed()).toList();
    }

    public record Item(Recipe.Summary recipe, Boolean canMake) {}
}
