package com.givemeameal.recipes.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.recipes.application.CompareRecipeAvailability;
import com.givemeameal.recipes.application.RecipeCatalogue;
import com.givemeameal.recipes.domain.Recipe;
import com.givemeameal.recipes.domain.RecipeAvailability;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/recipes")
class RecipeController {
    private final RecipeCatalogue catalogue;
    private final CompareRecipeAvailability comparison;

    RecipeController(RecipeCatalogue catalogue, CompareRecipeAvailability comparison) {
        this.catalogue = catalogue;
        this.comparison = comparison;
    }

    @GetMapping
    CatalogueView list() {
        return new CatalogueView(catalogue.listPublished());
    }

    @GetMapping("/{id}")
    DetailView detail(@PathVariable UUID id) {
        return DetailView.from(catalogue.findPublished(id).orElseThrow(NotFound::new));
    }

    @GetMapping("/{id}/availability")
    ResponseEntity<AvailabilityView> availability(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        var recipe = catalogue.findPublished(id).orElseThrow(NotFound::new);
        var actor = PantrySecurityConfig.actorFrom(jwt);
        List<AvailabilityItemView> items;
        try {
            items = comparison.compare(actor, recipe).stream().map(AvailabilityItemView::from).toList();
        } catch (DataAccessException | TransactionException error) {
            throw new PantryUnavailable();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new AvailabilityView(id, items));
    }

    @ExceptionHandler(PantryUnavailable.class)
    ResponseEntity<ProblemDetail> pantryUnavailable() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).cacheControl(CacheControl.noStore())
                .body(problem(HttpStatus.SERVICE_UNAVAILABLE, "PANTRY_COMPARISON_UNAVAILABLE", "Retry checking your pantry."));
    }

    @ExceptionHandler(NotFound.class)
    ProblemDetail notFound() {
        return problem(HttpStatus.NOT_FOUND, "RECIPE_NOT_FOUND", "The requested recipe was not found.");
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ProblemDetail catalogueUnavailable() {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "RECIPE_CATALOGUE_UNAVAILABLE", "Retry loading recipes.");
    }

    private static ProblemDetail problem(HttpStatus status, String code, String message) {
        var problem = ProblemDetail.forStatusAndDetail(status, message);
        problem.setProperty("code", code);
        return problem;
    }

    record CatalogueView(List<Recipe.Summary> items) {}
    record DetailView(UUID id, String title, int servings, List<IngredientView> ingredients, List<Recipe.Step> steps) {
        static DetailView from(Recipe recipe) {
            var ingredients = recipe.ingredients().stream()
                    .map(item -> new IngredientView(item.ingredientId(), item.name(), item.quantity().toPlainString(), item.unit()))
                    .toList();
            return new DetailView(recipe.id(), recipe.title(), recipe.servings(), ingredients, recipe.steps());
        }
    }
    record IngredientView(UUID ingredientId, String name, String quantity, String unit) {}
    record AvailabilityView(UUID recipeId, List<AvailabilityItemView> items) {}
    record AvailabilityItemView(UUID ingredientId, RecipeAvailability.Status status, String requiredQuantity,
                                String shortageQuantity, String unit, boolean otherUnitStockPresent) {
        static AvailabilityItemView from(RecipeAvailability.Item item) {
            return new AvailabilityItemView(item.ingredientId(), item.status(), item.requiredQuantity().toPlainString(),
                    item.shortageQuantity().toPlainString(), item.unit(), item.otherUnitStockPresent());
        }
    }
    private static final class NotFound extends RuntimeException {}
    private static final class PantryUnavailable extends RuntimeException {}
}
