package com.givemeameal.proposals.adapter.web;

import com.givemeameal.identity.adapter.security.PantrySecurityConfig;
import com.givemeameal.identity.application.PantryProvisioning;
import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.pantry.adapter.web.CommandFingerprint;
import com.givemeameal.pantry.application.PantryCommandExecutor;
import com.givemeameal.pantry.application.PantryCommandExecutor.CommandResponse;
import com.givemeameal.proposals.application.ConfirmProposal;
import com.givemeameal.proposals.application.InterpretationPort;
import com.givemeameal.proposals.application.ProposalReview;
import com.givemeameal.proposals.application.ProposalReview.DraftItem;
import com.givemeameal.proposals.application.ProposalStore.Proposal;
import com.givemeameal.proposals.domain.ProposalLifecycle;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping(ProposalController.ROUTE)
class ProposalController {
    static final String ROUTE = "/v1/pantry/proposals";

    private final PantryProvisioning provisioning;
    private final PantryCommandExecutor commands;
    private final ProposalReview review;
    private final ConfirmProposal confirm;
    private final ObjectProvider<InterpretationPort> interpretation;
    private final ObjectMapper json;
    private final String fingerprintSecret;

    ProposalController(PantryProvisioning provisioning, PantryCommandExecutor commands, ProposalReview review,
                       ConfirmProposal confirm, ObjectProvider<InterpretationPort> interpretation,
                       ObjectMapper json, @Value("${PANTRY_PROPOSAL_FINGERPRINT_SECRET:}") String fingerprintSecret) {
        this.provisioning = provisioning;
        this.commands = commands;
        this.review = review;
        this.confirm = confirm;
        this.interpretation = interpretation;
        this.json = json;
        this.fingerprintSecret = fingerprintSecret;
    }

    @PostMapping
    ResponseEntity<String> create(@AuthenticationPrincipal Jwt jwt, @RequestHeader("Idempotency-Key") UUID key,
                                  @RequestBody JsonNode body) {
        var instruction = body.path("instruction");
        if (!instruction.isTextual() || instruction.asString().isBlank() || instruction.asString().length() > 4_000) {
            throw new ProposalLifecycle.Rejected("UNSUPPORTED_INSTRUCTION");
        }
        byte[] secret = fingerprintSecret.getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new ProposalLifecycle.Rejected("INTERPRETATION_UNAVAILABLE");
        }
        var pantry = owner(jwt);
        byte[] fingerprint = CommandFingerprint.keyedHash(new SecretKeySpec(secret, "HmacSHA256"), "POST", ROUTE, body);
        var saved = commands.replay(pantry, key, fingerprint);
        if (saved.isPresent()) {
            requireDraftReplay(pantry, UUID.fromString(json.readTree(saved.get().body()).get("id").asString()));
            return response(saved.get());
        }
        InterpretationPort provider = interpretation.getIfAvailable();
        if (provider == null) {
            throw new ProposalLifecycle.Rejected("INTERPRETATION_UNAVAILABLE");
        }
        List<DraftItem> drafts;
        try {
            drafts = provider.interpret(instruction.asString()).stream().map(DraftItem::from).toList();
        } catch (RuntimeException failure) {
            throw new ProposalLifecycle.Rejected("INTERPRETATION_UNAVAILABLE");
        }
        if (drafts.isEmpty()) {
            throw new ProposalLifecycle.Rejected("UNSUPPORTED_INSTRUCTION");
        }
        var result = commands.execute(pantry, key, fingerprint, () -> draftResponse(pantry, 201, review.create(pantry, drafts)));
        requireDraftReplay(pantry, UUID.fromString(json.readTree(result.body()).get("id").asString()));
        return response(result);
    }

    @GetMapping("/{id}")
    ProposalView read(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        var pantry = owner(jwt);
        return view(pantry, review.read(pantry, id));
    }

    @PutMapping("/{id}/items")
    ResponseEntity<String> edit(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                @RequestHeader("Idempotency-Key") UUID key, @RequestBody JsonNode body) {
        var pantry = owner(jwt);
        var result = command(pantry, key, "PUT", id + "/items", body, () -> {
            var items = body.path("items");
            if (!items.isArray()) {
                throw new ProposalLifecycle.Rejected("INVALID_PROPOSAL_ITEMS");
            }
            var drafts = new java.util.ArrayList<DraftItem>();
            for (var item : items) {
                drafts.add(json.treeToValue(item, DraftItem.class));
            }
            return draftResponse(pantry, 200, review.edit(pantry, id, revision(body), drafts));
        });
        requireDraftReplay(pantry, id);
        return result;
    }

    @PostMapping("/{id}/cancellation")
    ResponseEntity<String> cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                  @RequestHeader("Idempotency-Key") UUID key, @RequestBody JsonNode body) {
        var pantry = owner(jwt);
        return command(pantry, key, "POST", id + "/cancellation", body,
                () -> draftResponse(pantry, 200, review.cancel(pantry, id, revision(body))));
    }

    @PostMapping("/{id}/confirmation")
    ResponseEntity<String> confirm(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
                                   @RequestHeader("Idempotency-Key") UUID key, @RequestBody JsonNode body) {
        var pantry = owner(jwt);
        return command(pantry, key, "POST", id + "/confirmation", body,
                () -> new CommandResponse(200, confirm.execute(pantry, id, revision(body), json::writeValueAsString)));
    }

    private ResponseEntity<String> command(OwnedPantry pantry, UUID key, String method, String suffix,
                                           JsonNode body, Supplier<CommandResponse> action) {
        return response(commands.execute(pantry, key, CommandFingerprint.hash(method, ROUTE + "/" + suffix, body), action));
    }

    private void requireDraftReplay(OwnedPantry pantry, UUID id) {
        var proposal = review.read(pantry, id);
        if (proposal.lifecycle().state() == ProposalLifecycle.State.CANCELLED && proposal.items().isEmpty()) {
            throw new ProposalLifecycle.Rejected("INVALID_PROPOSAL_STATE");
        }
    }

    private CommandResponse draftResponse(OwnedPantry pantry, int status, Proposal proposal) {
        return new CommandResponse(status, json.writeValueAsString(view(pantry, proposal)));
    }

    private ProposalView view(OwnedPantry pantry, Proposal proposal) {
        var state = proposal.lifecycle();
        return new ProposalView(proposal.id(), state.state(), state.revision(), state.createdAt(),
                state.updatedAt(), state.expiresAt(), proposal.items().stream().map(item -> new ItemView(
                        item.id(), item.operation(), item.ingredientId(), item.ingredientName(),
                        item.quantity() == null ? null : item.quantity().toPlainString(), item.unit(),
                        item.location(), item.expiryDate(), item.stockId(), item.selection(), item.issues(),
                        candidates(pantry, item), item.issues().stream().map(code -> new FieldIssue(code, field(code))).toList())).toList());
    }

    private Candidates candidates(OwnedPantry pantry, com.givemeameal.proposals.application.ProposalStore.Item item) {
        var choices = review.choices(pantry, item);
        return new Candidates(choices.ingredients(), choices.stock().stream().map(entry -> new StockCandidate(entry.id(),
                entry.key().ingredientId(), entry.ingredientName(), entry.quantity().decimal(), entry.key().unit(),
                entry.key().location(), entry.key().expiryDate(), entry.revision())).toList());
    }

    private static String field(String code) {
        if (code.startsWith("INGREDIENT")) return "ingredientId";
        if (code.contains("QUANTITY")) return "quantity";
        if (code.contains("UNIT")) return "unit";
        if (code.contains("TARGET")) return "stockId";
        if (code.contains("LOCATION")) return "location";
        if (code.contains("EXPIRY")) return "expiryDate";
        return "operation";
    }

    private static ResponseEntity<String> response(CommandResponse response) {
        return ResponseEntity.status(response.status()).contentType(MediaType.APPLICATION_JSON).body(response.body());
    }

    private OwnedPantry owner(Jwt jwt) {
        return provisioning.provision(PantrySecurityConfig.actorFrom(jwt));
    }

    private static long revision(JsonNode body) {
        var value = body.path("expectedRevision");
        if (!value.isIntegralNumber() || !value.canConvertToLong() || value.longValue() < 1) {
            throw new ProposalLifecycle.Rejected("INVALID_REVISION");
        }
        return value.longValue();
    }

    @ExceptionHandler(ProposalLifecycle.Rejected.class)
    ProblemDetail lifecycleProblem(ProposalLifecycle.Rejected error) {
        String code = error.getMessage();
        var status = switch (code) {
            case "PROPOSAL_EXPIRED" -> HttpStatus.GONE;
            case "STALE_REVISION", "INVALID_PROPOSAL_STATE" -> HttpStatus.CONFLICT;
            case "INVALID_REVISION" -> HttpStatus.BAD_REQUEST;
            case "INTERPRETATION_UNAVAILABLE" -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        return problem(status, code);
    }

    @ExceptionHandler(ConfirmProposal.ItemRejected.class)
    ProblemDetail itemProblem(ConfirmProposal.ItemRejected error) {
        var status = switch (error.getMessage()) {
            case "INSUFFICIENT_STOCK", "TARGET_CHANGED" -> HttpStatus.CONFLICT;
            default -> HttpStatus.UNPROCESSABLE_ENTITY;
        };
        var response = problem(status, error.getMessage());
        response.setProperty("itemId", error.itemId());
        return response;
    }

    private static ProblemDetail problem(HttpStatus status, String code) {
        var response = ProblemDetail.forStatusAndDetail(status, switch (code) {
            case "PROPOSAL_EXPIRED" -> "This draft has expired. Start a new draft.";
            case "STALE_REVISION" -> "This draft changed. Load and review the latest version.";
            case "INSUFFICIENT_STOCK" -> "There is not enough stock for the selected change.";
            case "INTERPRETATION_UNAVAILABLE" -> "Interpretation is temporarily unavailable.";
            default -> "Review the proposed changes and try again.";
        });
        response.setProperty("code", code);
        return response;
    }

    record ProposalView(UUID id, ProposalLifecycle.State state, long revision, Instant createdAt, Instant updatedAt,
                        Instant expiresAt, List<ItemView> items) {}
    record ItemView(UUID id, com.givemeameal.proposals.application.ProposalStore.Operation operation,
                    UUID ingredientId, String ingredientName, String quantity,
                    com.givemeameal.pantry.domain.StockEntry.Unit unit,
                    com.givemeameal.pantry.domain.StockEntry.Location location, java.time.LocalDate expiryDate,
                    UUID stockId, com.givemeameal.proposals.application.ProposalStore.Selection selection,
                    List<String> issues, Candidates candidates, List<FieldIssue> fieldIssues) {}
    record FieldIssue(String code, String field) {}
    record Candidates(List<com.givemeameal.ingredients.application.IngredientCatalog.Ingredient> ingredients,
                      List<StockCandidate> stock) {}
    record StockCandidate(UUID id, UUID ingredientId, String ingredientName, String quantity,
                          com.givemeameal.pantry.domain.StockEntry.Unit unit,
                          com.givemeameal.pantry.domain.StockEntry.Location location,
                          java.time.LocalDate expiryDate, long revision) {}
}
