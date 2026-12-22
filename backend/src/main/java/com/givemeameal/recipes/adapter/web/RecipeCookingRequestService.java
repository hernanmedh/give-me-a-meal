package com.givemeameal.recipes.adapter.web;

import com.givemeameal.identity.application.AuthenticatedActor;
import com.givemeameal.pantry.adapter.web.CommandFingerprint;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import com.givemeameal.recipes.application.RecordRecipeCooking;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
class RecipeCookingRequestService {
    private static final Pattern RECIPE_VERSION = Pattern.compile("[0-9a-f]{64}");

    private final RecordRecipeCooking cooking;
    private final ObjectMapper json;

    CommandResponse record(AuthenticatedActor actor, UUID recipeId, UUID key, RecordRecipeCooking.Request request) {
        if (request.pantryScope() == null || request.recipeVersion() == null
                || !RECIPE_VERSION.matcher(request.recipeVersion()).matches()) {
            throw new RecordRecipeCooking.InvalidConfirmation();
        }

        var route = "/v1/recipes/" + recipeId + "/cooking-actions";
        var fingerprint = CommandFingerprint.hash("POST", route, json.valueToTree(request));
        return cooking.execute(actor, recipeId, key, request, fingerprint);
    }
}
