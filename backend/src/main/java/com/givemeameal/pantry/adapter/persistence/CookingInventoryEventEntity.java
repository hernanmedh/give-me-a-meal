package com.givemeameal.pantry.adapter.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "pantry_inventory_event")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class CookingInventoryEventEntity implements Persistable<UUID> {
    // The event UUID is unique. PostgreSQL assigns the history sequence.
    @Id
    private UUID id;

    private UUID pantryId;
    private UUID originalStockId;
    private UUID operationGroupId;
    private String action;
    private UUID actorId;
    private String source;
    private Instant occurredAt;

    @JdbcTypeCode(SqlTypes.JSON)
    private String beforeSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    private String afterSnapshot;

    private BigDecimal quantityDelta;
    private String deltaUnit;
    private UUID recipeId;
    private String recipeTitle;

    @Transient
    private boolean newEvent = true;

    CookingInventoryEventEntity(UUID pantryId, UUID stockId, UUID actionId, UUID actorId, Instant occurredAt,
                                String beforeSnapshot, String afterSnapshot, BigDecimal quantityDelta, String deltaUnit,
                                UUID recipeId, String recipeTitle) {
        this.id = UUID.randomUUID();
        this.pantryId = pantryId;
        this.originalStockId = stockId;
        this.operationGroupId = actionId;
        this.action = "CONSUME";
        this.actorId = actorId;
        this.source = "RECIPE_COOKING";
        this.occurredAt = occurredAt;
        this.beforeSnapshot = beforeSnapshot;
        this.afterSnapshot = afterSnapshot;
        this.quantityDelta = quantityDelta;
        this.deltaUnit = deltaUnit;
        this.recipeId = recipeId;
        this.recipeTitle = recipeTitle;
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    public boolean isNew() {
        return newEvent;
    }

    @PostLoad
    @PostPersist
    void markPersisted() {
        newEvent = false;
    }
}
