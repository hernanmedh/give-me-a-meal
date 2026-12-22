package com.givemeameal.recipes.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.recipes.application.RecordRecipeCooking;
import com.givemeameal.recipes.application.BrowseRecipes;
import com.givemeameal.recipes.application.CompareRecipeAvailability;
import com.givemeameal.recipes.application.RecipeCatalogue;
import com.givemeameal.recipes.adapter.web.RecipeViews.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/recipes")
@RequiredArgsConstructor
class RecipeController {
    private final RecipeCatalogue catalogue;
    private final CompareRecipeAvailability comparison;
    private final BrowseRecipes browse;

    private final RecipeCookingRequestService cooking;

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
        var result = comparison.compareReviewed(actor, recipe);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(AvailabilityView.from(id, result));
    }

    @PostMapping("/{id}/cooking-actions")
    ResponseEntity<String> cooked(@PathVariable UUID id, @AuthenticationPrincipal Jwt jwt,
                                 @RequestHeader("Idempotency-Key") UUID key,
                                 @RequestBody RecordRecipeCooking.Request request) {
        var response = cooking.record(PantrySecurityConfig.actorFrom(jwt), id, key, request);
        return ResponseEntity.status(response.status()).contentType(MediaType.APPLICATION_JSON)
                .cacheControl(CacheControl.noStore()).body(response.body());
    }
}
