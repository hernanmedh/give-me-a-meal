package com.givemeameal.ingredients.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.identity.application.PantryProvisioning;
import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.ingredients.application.IngredientCatalog.IngredientAlreadyKnown;
import com.givemeameal.ingredients.application.IngredientCatalog.Resolution;
import com.givemeameal.pantry.adapter.web.CommandFingerprint;
import com.givemeameal.pantry.application.PantryCommandExecutor;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping(IngredientsController.ROUTE)
public class IngredientsController {
    static final String ROUTE = "/v1/pantry/ingredients";
    private final PantryProvisioning provisioning;
    private final IngredientCatalog catalog;
    private final PantryCommandExecutor commands;
    private final ObjectMapper json;

    public IngredientsController(PantryProvisioning provisioning, IngredientCatalog catalog,
                                 PantryCommandExecutor commands, ObjectMapper json) {
        this.provisioning = provisioning;
        this.catalog = catalog;
        this.commands = commands;
        this.json = json;
    }

    @GetMapping("/resolve")
    public Resolution resolve(@AuthenticationPrincipal Jwt token, @RequestParam String name) {
        requireName(name);
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        return catalog.resolve(pantry.pantryId(), name);
    }

    @PostMapping
    public ResponseEntity<String> create(@AuthenticationPrincipal Jwt token,
                                         @RequestHeader("Idempotency-Key") UUID commandId,
                                         @RequestBody JsonNode request) {
        var nameNode = request.path("name");
        if (!request.isObject() || request.size() != 1 || !nameNode.isTextual()) {
            throw new InvalidIngredientName();
        }
        String name = requireName(nameNode.asString());
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        var response = commands.execute(pantry, commandId, CommandFingerprint.hash("POST", ROUTE, request),
                () -> new CommandResponse(201, json.writeValueAsString(catalog.createPrivate(pantry.pantryId(), name))));
        return ResponseEntity.status(response.status()).contentType(MediaType.APPLICATION_JSON).body(response.body());
    }

    @ExceptionHandler(IngredientAlreadyKnown.class)
    ProblemDetail alreadyKnown(IngredientAlreadyKnown error) {
        var response = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "That ingredient name is already known.");
        response.setProperty("code", "INGREDIENT_ALREADY_KNOWN");
        response.setProperty("candidates", error.resolution().candidates());
        return response;
    }

    @ExceptionHandler(InvalidIngredientName.class)
    ProblemDetail invalidName() {
        var response = ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_ENTITY, "An ingredient name is required.");
        response.setProperty("code", "INGREDIENT_NAME_REQUIRED");
        return response;
    }

    private static String requireName(String name) {
        try {
            IngredientCatalog.normalize(name);
            return name;
        } catch (IllegalArgumentException e) {
            throw new InvalidIngredientName();
        }
    }

    private static final class InvalidIngredientName extends RuntimeException {}
}
