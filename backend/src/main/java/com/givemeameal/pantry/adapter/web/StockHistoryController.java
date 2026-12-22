package com.givemeameal.pantry.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.identity.application.PantryProvisioning;
import com.givemeameal.pantry.application.StockHistoryQuery;
import com.givemeameal.pantry.application.StockHistoryQuery.Cursor;
import com.givemeameal.pantry.application.StockHistoryQuery.Event;
import com.givemeameal.pantry.application.StockHistoryQuery.HistoryChanged;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
public class StockHistoryController {
    private final PantryProvisioning provisioning;
    private final StockHistoryQuery history;
    private final ObjectMapper json;

    public StockHistoryController(PantryProvisioning provisioning, StockHistoryQuery history, ObjectMapper json) {
        this.provisioning = provisioning;
        this.history = history;
        this.json = json;
    }

    @GetMapping("/v1/pantry/history")
    public HistoryResponse pantry(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String cursor,
                                  @RequestParam(defaultValue = "50") int limit) {
        return history(jwt, null, cursor, limit);
    }

    @GetMapping("/v1/pantry/stock/{id}/history")
    public HistoryResponse stock(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                 @RequestParam(required = false) String cursor,
                                 @RequestParam(defaultValue = "50") int limit) {
        return history(jwt, id, cursor, limit);
    }

    private HistoryResponse history(Jwt jwt, UUID stockId, String cursor, int limit) {
        if (limit < 1 || limit > 100) {
            throw new InvalidPage("INVALID_LIMIT");
        }
        UUID pantryId = provisioning.provision(PantrySecurityConfig.actorFrom(jwt)).pantryId();
        String scope = pantryId + "|" + stockId + "|";
        try {
            var page = history.list(pantryId, stockId, cursor == null ? null : decode(scope, cursor), limit);
            return new HistoryResponse(page.rootId(), page.items().stream().map(this::view).toList(),
                    page.next() == null ? null : encode(scope, page.next()));
        } catch (HistoryChanged changed) {
            throw new StaleHistory(stockId);
        }
    }

    private EventView view(Event event) {
        return new EventView(event.eventId(), event.originalStockId(), event.operationGroupId(), event.action(),
                event.actorId(), event.source(), event.occurredAt(),
                event.before() == null ? null : json.readTree(event.before()), json.readTree(event.after()),
                event.quantityDelta(), event.deltaUnit(), event.merge(), event.recipeId(), event.recipeTitle());
    }

    private static String encode(String scope, Cursor cursor) {
        String value = scope + cursor.rootId() + "|" + cursor.lineageVersion() + "|" + cursor.watermark()
                + "|" + cursor.before();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private static Cursor decode(String scope, String encoded) {
        try {
            if (encoded.length() <= 256) {
                String raw = new String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8);
                if (raw.startsWith(scope)) {
                    String[] fields = raw.substring(scope.length()).split("\\|", -1);
                    if (fields.length == 4) {
                        UUID root = "null".equals(fields[0]) ? null : UUID.fromString(fields[0]);
                        long version = Long.parseLong(fields[1]);
                        long watermark = Long.parseLong(fields[2]);
                        long before = Long.parseLong(fields[3]);
                        if (version >= 0 && before > 0 && watermark >= before) {
                            return new Cursor(root, version, watermark, before);
                        }
                    }
                }
            }
        } catch (IllegalArgumentException ignored) {
            // Malformed and out-of-scope cursors share one error.
        }
        throw new InvalidPage("INVALID_CURSOR");
    }

    @ExceptionHandler(InvalidPage.class)
    ProblemDetail invalidPage(InvalidPage error) {
        var response = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Refresh history or use a page size from 1 to 100.");
        response.setProperty("code", error.getMessage());
        return response;
    }

    @ExceptionHandler(StaleHistory.class)
    ProblemDetail staleHistory(StaleHistory error) {
        var response = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "History changed. Start at the first page.");
        response.setProperty("code", "HISTORY_CHANGED");
        response.setProperty("requestedStockId", error.stockId);
        response.setProperty("firstPage", "/v1/pantry/stock/" + error.stockId + "/history");
        return response;
    }

    private static final class InvalidPage extends RuntimeException {
        InvalidPage(String code) { super(code); }
    }

    private static final class StaleHistory extends RuntimeException {
        final UUID stockId;
        StaleHistory(UUID stockId) { this.stockId = stockId; }
    }

    public record HistoryResponse(UUID resolvedStockId, List<EventView> items, String nextCursor) {}
    public record EventView(UUID eventId, UUID originalStockId, UUID operationGroupId, String action,
                            UUID actorId, String source, Instant occurredAt, JsonNode before, JsonNode after,
                            String quantityDelta, String deltaUnit, StockHistoryQuery.Merge merge,
                            UUID recipeId, String recipeTitle) {}
}
