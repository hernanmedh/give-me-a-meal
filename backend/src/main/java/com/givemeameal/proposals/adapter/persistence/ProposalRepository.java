package com.givemeameal.proposals.adapter.persistence;

import com.givemeameal.pantry.domain.StockEntry.Key;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import com.givemeameal.proposals.application.ProposalStore;
import com.givemeameal.proposals.application.ProposalRetention;
import com.givemeameal.proposals.application.ProposalRetention.Candidate;
import com.givemeameal.identity.application.PantryProvisioning.OwnedPantry;
import com.givemeameal.proposals.domain.ProposalLifecycle;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Repository
class ProposalRepository implements ProposalStore, ProposalRetention.Store {
    private static final TypeReference<List<String>> ISSUES = new TypeReference<>() {};
    private final JdbcClient jdbc;
    private final ObjectMapper json;

    ProposalRepository(JdbcClient jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    @org.springframework.transaction.annotation.Transactional(readOnly = true,
            isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Optional<Proposal> find(UUID pantryId, UUID id) {
        var header = jdbc.sql("""
                SELECT state, revision, created_at, updated_at, expires_at, confirmed_result
                FROM pantry_proposal WHERE pantry_id = :pantry AND id = :id
                """).param("pantry", pantryId).param("id", id)
                .query((row, index) -> new Proposal(id, new ProposalLifecycle(
                        ProposalLifecycle.State.valueOf(row.getString("state")), row.getLong("revision"),
                        instant(row, "created_at"), instant(row, "updated_at"), instant(row, "expires_at")),
                        List.of(), row.getString("confirmed_result"))).optional();
        return header.map(proposal -> new Proposal(id, proposal.lifecycle(), items(pantryId, id),
                proposal.confirmedResult()));
    }

    @Override
    public void insert(UUID pantryId, Proposal proposal) {
        var phase = proposal.lifecycle();
        jdbc.sql("""
                INSERT INTO pantry_proposal (pantry_id, id, state, revision, created_at, updated_at, expires_at, confirmed_result)
                VALUES (:pantry, :id, :state, :revision, :created, :updated, :expires, :result)
                """).param("pantry", pantryId).param("id", proposal.id()).param("state", phase.state().name())
                .param("revision", phase.revision()).param("created", timestamp(phase.createdAt()))
                .param("updated", timestamp(phase.updatedAt())).param("expires", timestamp(phase.expiresAt()))
                .param("result", proposal.confirmedResult()).update();
        insertItems(pantryId, proposal);
    }

    @Override
    public void replaceDraft(UUID pantryId, Proposal proposal) {
        updateLifecycle(pantryId, proposal.id(), proposal.lifecycle(), null);
        removeDraftItems(pantryId, proposal.id());
        insertItems(pantryId, proposal);
    }

    @Override
    public void updateLifecycle(UUID pantryId, UUID id, ProposalLifecycle lifecycle, String confirmedResult) {
        int changed = jdbc.sql("""
                UPDATE pantry_proposal SET state = :state, revision = :revision, updated_at = :updated,
                    expires_at = :expires, confirmed_result = :result
                WHERE pantry_id = :pantry AND id = :id
                """).param("pantry", pantryId).param("id", id).param("state", lifecycle.state().name())
                .param("revision", lifecycle.revision()).param("updated", timestamp(lifecycle.updatedAt()))
                .param("expires", timestamp(lifecycle.expiresAt())).param("result", confirmedResult).update();
        if (changed != 1) {
            throw new IllegalStateException("Expected one proposal to update");
        }
    }

    @Override
    public void removeDraftItems(UUID pantryId, UUID id) {
        jdbc.sql("DELETE FROM pantry_proposal_item WHERE pantry_id = :pantry AND proposal_id = :id")
                .param("pantry", pantryId).param("id", id).update();
    }

    @Override
    public List<Candidate> cleanupCandidates(Instant now, int limit) {
        return jdbc.sql("""
                SELECT p.id, p.pantry_id, owner.owner_id
                FROM pantry_proposal p JOIN pantry owner ON owner.id = p.pantry_id
                WHERE (p.state = 'PENDING' AND p.expires_at <= :now
                    OR p.state = 'CANCELLED' AND p.updated_at <= :cancelledBefore)
                  AND EXISTS (SELECT 1 FROM pantry_proposal_item i WHERE i.pantry_id = p.pantry_id AND i.proposal_id = p.id)
                ORDER BY p.updated_at, p.id LIMIT :limit
                """).param("now", timestamp(now)).param("cancelledBefore", timestamp(now.minusSeconds(30L * 86400)))
                .param("limit", limit).query((row, index) -> new Candidate(
                        new OwnedPantry(row.getObject("owner_id", UUID.class), row.getObject("pantry_id", UUID.class)),
                        row.getObject("id", UUID.class))).list();
    }

    @Override
    public void scrubDraftReceipts(UUID pantryId, UUID proposalId) {
        jdbc.sql("""
                UPDATE pantry_command_receipt
                SET response_body = jsonb_build_object('id', CAST(:id AS uuid))::text
                WHERE pantry_id = :pantry AND CAST(response_body AS jsonb)->>'id' = :key
                  AND CAST(response_body AS jsonb)->>'state' = 'PENDING'
                """).param("pantry", pantryId).param("id", proposalId)
                .param("key", proposalId.toString()).update();
    }

    private List<Item> items(UUID pantryId, UUID id) {
        return jdbc.sql("""
                SELECT * FROM pantry_proposal_item WHERE pantry_id = :pantry AND proposal_id = :id
                ORDER BY ordinal
                """).param("pantry", pantryId).param("id", id).query((row, index) -> {
                    String key = row.getString("reviewed_key");
                    return new Item(row.getObject("item_id", UUID.class), valueOf(Operation.class, row.getString("operation")),
                            row.getObject("ingredient_id", UUID.class), row.getString("ingredient_name"),
                            row.getBigDecimal("quantity"), valueOf(Unit.class, row.getString("unit")),
                            valueOf(Location.class, row.getString("location")), row.getObject("expiry_date", LocalDate.class),
                            row.getObject("stock_id", UUID.class), key == null ? null : json.readValue(key, Key.class),
                            valueOf(Selection.class, row.getString("selection")), json.readValue(row.getString("issues"), ISSUES));
                }).list();
    }

    private void insertItems(UUID pantryId, Proposal proposal) {
        for (int ordinal = 0; ordinal < proposal.items().size(); ordinal++) {
            Item item = proposal.items().get(ordinal);
            jdbc.sql("""
                    INSERT INTO pantry_proposal_item (pantry_id, proposal_id, item_id, ordinal, operation, ingredient_id,
                        ingredient_name, quantity, unit, location, expiry_date, stock_id, reviewed_key, selection, issues)
                    VALUES (:pantry, :proposal, :id, :ordinal, :operation, :ingredient, :name, :quantity, :unit,
                        :location, :expiry, :stock, CAST(:key AS jsonb), :selection, CAST(:issues AS jsonb))
                    """).param("pantry", pantryId).param("proposal", proposal.id()).param("id", item.id())
                    .param("ordinal", ordinal).param("operation", name(item.operation()))
                    .param("ingredient", item.ingredientId()).param("name", item.ingredientName())
                    .param("quantity", item.quantity()).param("unit", name(item.unit()))
                    .param("location", name(item.location())).param("expiry", item.expiryDate())
                    .param("stock", item.stockId()).param("selection", name(item.selection()))
                    .param("key", item.reviewedKey() == null ? null : json.writeValueAsString(item.reviewedKey()))
                    .param("issues", json.writeValueAsString(item.issues())).update();
        }
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static <E extends Enum<E>> E valueOf(Class<E> type, String value) {
        return value == null ? null : Enum.valueOf(type, value);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        var timestamp = row.getObject(column, OffsetDateTime.class);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static OffsetDateTime timestamp(Instant value) {
        return value == null ? null : value.atOffset(ZoneOffset.UTC);
    }
}
