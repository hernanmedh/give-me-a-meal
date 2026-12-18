package com.givemeameal.pantry.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.identity.application.PantryProvisioning;
import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.pantry.application.AddStock;
import com.givemeameal.pantry.application.AddStock.IngredientResolutionRequired;
import com.givemeameal.pantry.application.AdjustStock;
import com.givemeameal.pantry.application.AdjustStock.CorrectionPatch;
import com.givemeameal.pantry.application.AdjustStock.Deduction;
import com.givemeameal.pantry.application.AdjustStock.EntryMerged;
import com.givemeameal.pantry.application.PantryCommandExecutor;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import com.givemeameal.pantry.application.StockQuery;
import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.Quantity.InvalidQuantity;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockAdjustment;
import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping(StockController.ROUTE)
public class StockController {
    static final String ROUTE = "/v1/pantry/stock";
    private static final String ADDITIONS = "/additions";
    private static final Set<String> CORRECTION_FIELDS = Set.of("expectedRevision", "ingredientId", "unit", "quantity", "location", "expiryDate");
    private final PantryProvisioning provisioning;
    private final PantryCommandExecutor commands;
    private final AddStock addStock;
    private final AdjustStock adjustStock;
    private final StockQuery stockQuery;
    private final ObjectMapper json;

    public StockController(PantryProvisioning provisioning, PantryCommandExecutor commands, AddStock addStock,
                           AdjustStock adjustStock, StockQuery stockQuery, ObjectMapper json) {
        this.provisioning = provisioning;
        this.commands = commands;
        this.addStock = addStock;
        this.adjustStock = adjustStock;
        this.stockQuery = stockQuery;
        this.json = json;
    }

    @PostMapping(ADDITIONS)
    public ResponseEntity<String> add(@AuthenticationPrincipal Jwt token,
                                      @RequestHeader("Idempotency-Key") UUID commandId,
                                      @RequestBody JsonNode body) {
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        var result = commands.execute(pantry, commandId, CommandFingerprint.hash("POST", ROUTE + ADDITIONS, body), () -> {
            String id = text(body, "ingredientId");
            String name = text(body, "ingredientName");
            if ((id == null) == (name == null)) {
                throw invalid("INGREDIENT_REQUIRED", "Supply either an ingredient ID or an ingredient name.");
            }
            if (name != null) {
                try {
                    IngredientCatalog.normalize(name);
                } catch (IllegalArgumentException e) {
                    throw invalid("INGREDIENT_REQUIRED", "Enter an ingredient name.");
                }
            }
            var quantity = Quantity.positive(text(body, "quantity"));
            var unit = unit(text(body, "unit"));
            var location = location(text(body, "location"));
            var expiryDate = expiryDate(text(body, "expiryDate"));
            var added = addStock.execute(pantry, id == null ? null : uuid(id), name, quantity, unit, location, expiryDate);
            var response = new Addition(StockView.from(added.stock(), added.pantryDate()), List.of(added.eventId()));
            return new CommandResponse(added.created() ? 201 : 200, json.writeValueAsString(response));
        });
        return ResponseEntity.status(result.status()).contentType(MediaType.APPLICATION_JSON).body(result.body());
    }

    @GetMapping
    public StockPage list(@AuthenticationPrincipal Jwt token, @RequestParam(required = false) UUID ingredientId,
                          @RequestParam(required = false) String location, @RequestParam(required = false) String cursor,
                          @RequestParam(defaultValue = "50") int limit) {
        if (limit < 1 || limit > 100) {
            throw badRequest("INVALID_LIMIT", "Use a page size from 1 to 100.");
        }
        Location locationFilter = "UNSPECIFIED".equals(location) ? null : location(location);
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        String scope = pantry.pantryId() + "|" + ingredientId + "|" + location + "|";
        UUID after = cursor == null ? null : decodeCursor(scope, cursor);
        var page = stockQuery.list(pantry.pantryId(), ingredientId, locationFilter, location != null, after, limit);
        var items = page.items().stream().map(entry -> StockView.from(entry, page.pantryDate())).toList();
        return new StockPage(items, page.nextId() == null ? null : Base64.getUrlEncoder().withoutPadding()
                .encodeToString((scope + page.nextId()).getBytes(StandardCharsets.UTF_8)));
    }

    @GetMapping("/{id}")
    public StockView get(@AuthenticationPrincipal Jwt token, @PathVariable UUID id) {
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        return StockView.from(adjustStock.activeEntry(pantry, id), stockQuery.currentDate(pantry.pantryId()));
    }

    @PostMapping("/{id}/deductions")
    public ResponseEntity<String> deduct(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
                                         @RequestHeader("Idempotency-Key") UUID commandId, @RequestBody JsonNode body) {
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        return adjustment(pantry, commandId, "POST", ROUTE + "/" + id + "/deductions", body, () -> {
            JsonNode reviewed = body.path("reviewedKey");
            if (!reviewed.isObject() || !reviewed.has("location") || !reviewed.has("expiryDate")) {
                throw invalid("TARGET_REQUIRED", "Review and select a stock entry first.");
            }
            var key = new Key(uuid(text(reviewed, "ingredientId")), unit(text(reviewed, "unit")),
                    location(text(reviewed, "location")), expiryDate(text(reviewed, "expiryDate")));
            Deduction operation;
            try {
                String action = text(body, "operation");
                operation = Deduction.valueOf(action == null ? "" : action);
            } catch (IllegalArgumentException e) {
                throw invalid("INVALID_OPERATION", "Choose consume or discard.");
            }
            return adjustStock.deduct(pantry, id, key, unit(text(body, "unit")),
                    Quantity.positive(text(body, "quantity")), operation);
        });
    }

    @PutMapping("/{id}/quantity")
    public ResponseEntity<String> set(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
                                      @RequestHeader("Idempotency-Key") UUID commandId, @RequestBody JsonNode body) {
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        return adjustment(pantry, commandId, "PUT", ROUTE + "/" + id + "/quantity", body, () ->
                adjustStock.set(pantry, id, revision(body), unit(text(body, "unit")), Quantity.parse(text(body, "quantity"))));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<String> correct(@AuthenticationPrincipal Jwt token, @PathVariable UUID id,
                                          @RequestHeader("Idempotency-Key") UUID commandId, @RequestBody JsonNode body) {
        var pantry = provisioning.provision(PantrySecurityConfig.actorFrom(token));
        return adjustment(pantry, commandId, "PATCH", ROUTE + "/" + id, body, () -> {
            long expectedRevision = revision(body);
            if (body.size() <= 1 || !CORRECTION_FIELDS.containsAll(body.propertyNames())) {
                throw invalid("INVALID_CORRECTION", "Choose one or more fields to correct.");
            }
            String ingredientId = text(body, "ingredientId");
            return adjustStock.correct(pantry, id, expectedRevision, new CorrectionPatch(
                    body.has("ingredientId") ? uuid(ingredientId) : null,
                    body.has("unit") ? unit(text(body, "unit")) : null,
                    body.has("quantity") ? Quantity.parse(text(body, "quantity")) : null,
                    body.has("location"), location(text(body, "location")),
                    body.has("expiryDate"), expiryDate(text(body, "expiryDate"))));
        });
    }

    private ResponseEntity<String> adjustment(OwnedPantry pantry, UUID commandId, String method, String route,
                                              JsonNode body, Supplier<AdjustStock.Result> operation) {
        var result = commands.execute(pantry, commandId, CommandFingerprint.hash(method, route, body), () -> {
            var adjusted = operation.get();
            var view = StockView.from(adjusted.stock(), adjusted.pantryDate());
            return new CommandResponse(200, json.writeValueAsString(
                    new Adjustment(view, adjusted.eventIds(), adjusted.mergedFromStockId())));
        });
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(result.body());
    }

    private static long revision(JsonNode body) {
        var revision = body.path("expectedRevision");
        if (!revision.isIntegralNumber() || !revision.canConvertToLong() || revision.longValue() < 1) {
            throw badRequest("INVALID_REVISION", "Supply the revision from the reviewed stock entry.");
        }
        return revision.longValue();
    }

    @ExceptionHandler(StockAdjustment.Rejected.class)
    ProblemDetail adjustmentProblem(StockAdjustment.Rejected failure) {
        String code = failure.getMessage();
        var current = failure.current();
        ProblemDetail response = switch (code) {
            case "QUANTITY_REQUIRED" -> problem(invalid(code, "Enter the replacement quantity in the new unit."));
            case "UNIT_MISMATCH" -> problem(invalid(code, "Use the entry’s recorded unit."));
            case "INSUFFICIENT_STOCK" -> problem(new InputProblem(HttpStatus.CONFLICT, code, "There is not enough stock."));
            case "STALE_REVISION" -> problem(new InputProblem(HttpStatus.CONFLICT, code, "Review the latest stock balance."));
            default -> problem(new InputProblem(HttpStatus.CONFLICT, code, "The reviewed stock entry has changed."));
        };
        response.setProperty("stockId", current.id());
        response.setProperty("currentRevision", current.revision());
        response.setProperty("quantity", current.quantity().decimal());
        response.setProperty("unit", current.key().unit());
        response.setProperty("currentStock", ROUTE + "/" + current.id());
        return response;
    }

    @ExceptionHandler(EntryMerged.class)
    ProblemDetail mergedProblem(EntryMerged failure) {
        var response = problem(new InputProblem(HttpStatus.CONFLICT, "ENTRY_MERGED",
                "This stock entry was merged. Review the resulting entry before retrying."));
        response.setProperty("requestedStockId", failure.requestedId());
        response.setProperty("resolvedStockId", failure.survivingId());
        response.setProperty("history", ROUTE + "/" + failure.survivingId() + "/history");
        return response;
    }


    private static UUID decodeCursor(String scope, String cursor) {
        try {
            if (cursor.length() <= 200) {
                String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
                if (decoded.startsWith(scope) && decoded.length() == scope.length() + 36) {
                    return UUID.fromString(decoded.substring(scope.length()));
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Malformed and out-of-scope cursors share the same response.
        }
        throw badRequest("INVALID_CURSOR", "Refresh the stock list and retry.");
    }

    private static String text(JsonNode body, String field) {
        if (!body.isObject()) {
            throw badRequest("INVALID_BODY", "Send a JSON object.");
        }
        var value = body.path(field);
        if (value.isMissingNode() || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw invalid("quantity".equals(field) ? "INVALID_QUANTITY" : "INVALID_FIELD",
                    "Use a string for " + field + ".");
        }
        return value.asString();
    }

    private static Unit unit(String value) {
        if (value == null) {
            throw invalid("UNIT_REQUIRED", "Select a unit.");
        }
        try {
            return Unit.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw invalid("UNSUPPORTED_UNIT", "Select count, g, kg, mL, or L.");
        }
    }

    private static Location location(String value) {
        if (value == null) {
            return null;
        }
        try {
            return Location.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw badRequest("INVALID_LOCATION", "Select a supported location.");
        }
    }

    private static LocalDate expiryDate(String value) {
        if (value == null) {
            return null;
        }
        try {
            LocalDate date = LocalDate.parse(value);
            if (date.getYear() >= 1 && date.getYear() <= 9999) {
                return date;
            }
        } catch (DateTimeParseException ignored) {
            // Return the same error for invalid dates.
        }
        throw invalid("INVALID_EXPIRY_DATE", "Enter an expiry date in YYYY-MM-DD format.");
    }

    private static UUID uuid(String value) {
        if (value == null) {
            throw badRequest("INVALID_ID", "Enter a valid ingredient ID.");
        }
        try {
            UUID id = UUID.fromString(value);
            if (id.toString().equalsIgnoreCase(value)) {
                return id;
            }
        } catch (IllegalArgumentException ignored) {
            // Report malformed identifiers consistently.
        }
        throw badRequest("INVALID_ID", "Enter a valid ingredient ID.");
    }

    @ExceptionHandler(InvalidQuantity.class)
    ProblemDetail quantityProblem(InvalidQuantity failure) {
        String detail = switch (failure.getMessage()) {
            case "QUANTITY_REQUIRED" -> "Enter a quantity.";
            case "QUANTITY_LIMIT_EXCEEDED" -> "The quantity or resulting balance exceeds 999,999,999,999.999.";
            default -> "Enter a positive quantity in increments of 0.001.";
        };
        return problem(invalid(failure.getMessage(), detail));
    }

    @ExceptionHandler(IngredientResolutionRequired.class)
    ProblemDetail ingredientProblem(IngredientResolutionRequired failure) {
        var response = problem(invalid(failure.code(), "Choose a known ingredient or create a private one."));
        response.setProperty("candidates", failure.candidates());
        return response;
    }

    @ExceptionHandler(InputProblem.class)
    ProblemDetail problem(InputProblem error) {
        var response = ProblemDetail.forStatusAndDetail(error.status, error.getMessage());
        response.setProperty("code", error.code);
        return response;
    }

    private static InputProblem invalid(String code, String detail) {
        return new InputProblem(HttpStatus.UNPROCESSABLE_ENTITY, code, detail);
    }

    private static InputProblem badRequest(String code, String detail) {
        return new InputProblem(HttpStatus.BAD_REQUEST, code, detail);
    }

    private static final class InputProblem extends RuntimeException {
        final HttpStatus status;
        final String code;
        InputProblem(HttpStatus status, String code, String detail) {
            super(detail);
            this.status = status;
            this.code = code;
        }
    }

    public record Adjustment(StockView stock, List<UUID> eventIds, UUID mergedFromStockId) {}
    public record Addition(StockView stock, List<UUID> eventIds) {}
    public record StockPage(List<StockView> items, String nextCursor) {}
    public record StockView(UUID id, UUID ingredientId, String ingredientName, String quantity, Unit unit,
                            Location location, LocalDate expiryDate, boolean expired, long revision) {
        static StockView from(StockEntry entry, LocalDate today) {
            var key = entry.key();
            return new StockView(entry.id(), key.ingredientId(), entry.ingredientName(), entry.quantity().decimal(),
                    key.unit(), key.location(), key.expiryDate(),
                    key.expiryDate() != null && key.expiryDate().isBefore(today), entry.revision());
        }
    }
}
