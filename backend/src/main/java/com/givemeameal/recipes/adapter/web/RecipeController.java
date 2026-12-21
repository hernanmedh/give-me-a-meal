package com.givemeameal.recipes.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.recipes.application.BrowseRecipes;
import com.givemeameal.recipes.application.CompareRecipeAvailability;
import com.givemeameal.recipes.application.RecipeCatalogue;
import com.givemeameal.recipes.adapter.web.RecipeViews.*;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/recipes")
class RecipeController {
    private final RecipeCatalogue catalogue;
    private final CompareRecipeAvailability comparison;
    private final BrowseRecipes browse;

    RecipeController(RecipeCatalogue catalogue, CompareRecipeAvailability comparison, BrowseRecipes browse) {
        this.catalogue = catalogue;
        this.comparison = comparison;
        this.browse = browse;
    }

    @GetMapping
    ResponseEntity<CatalogueView> list(@AuthenticationPrincipal Jwt jwt) {
        var items = browse.list(PantrySecurityConfig.actorFrom(jwt)).stream().map(SummaryView::from).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new CatalogueView(items));
    }

    @GetMapping("/{id}")
    DetailView detail(@PathVariable UUID id) {
        return DetailView.from(catalogue.findPublished(id).orElseThrow(NotFound::new));
    }

    @GetMapping("/{id}/availability")
    ResponseEntity<AvailabilityView> availability(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt) {
        var recipe = catalogue.findPublished(id).orElseThrow(NotFound::new);
        var actor = PantrySecurityConfig.actorFrom(jwt);
        var items = comparison.compare(actor, recipe).stream().map(AvailabilityItemView::from).toList();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new AvailabilityView(id, items));
    }
}
