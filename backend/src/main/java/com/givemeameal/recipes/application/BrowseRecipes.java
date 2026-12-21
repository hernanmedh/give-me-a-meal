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
        return candidates.stream().map(candidate -> rank(candidate, stock))
                .sorted(Comparator.comparing(Ranked::noMatchingStock)
                        .thenComparingLong(Ranked::shortages)
                        .thenComparingLong(Ranked::missing))
                .map(Ranked::item).toList();
    }

    private static Ranked rank(RecipeCatalogue.Candidate candidate, List<RecipeAvailability.StockAmount> stock) {
        var coverage = RecipeAvailability.compare(candidate.requirements(), stock);
        long shortages = coverage.stream()
                .filter(item -> item.status() != RecipeAvailability.Status.AVAILABLE).count();
        long missing = coverage.stream()
                .filter(item -> item.status() == RecipeAvailability.Status.MISSING).count();
        var item = new Item(candidate.summary(), !coverage.isEmpty() && shortages == 0);
        return new Ranked(item, missing == coverage.size(), shortages, missing);
    }

    private record Ranked(Item item, boolean noMatchingStock, long shortages, long missing) {}
    public record Item(Recipe.Summary recipe, Boolean canMake) {}
}
