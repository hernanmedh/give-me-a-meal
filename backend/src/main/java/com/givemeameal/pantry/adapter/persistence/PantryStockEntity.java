package com.givemeameal.pantry.adapter.persistence;

import com.givemeameal.ingredients.adapter.persistence.IngredientReferenceEntity;
import com.givemeameal.pantry.domain.StockEntry.Location;
import com.givemeameal.pantry.domain.StockEntry.Unit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "pantry_stock")
@IdClass(PantryStockEntity.StockId.class)
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PantryStockEntity {
    @Id
    private UUID pantryId;

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ingredient_id")
    private IngredientReferenceEntity ingredient;

    @Enumerated(EnumType.STRING)
    private Unit unit;

    @Enumerated(EnumType.STRING)
    private Location location;

    private LocalDate expiryDate;
    private BigDecimal quantity;
    private long revision;

    @Column(name = "merged_into_id")
    private UUID mergedIntoId;

    record StockId(UUID pantryId, UUID id) {}
}
