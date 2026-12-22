package com.givemeameal.pantry.adapter.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PantryStockJpaRepository extends JpaRepository<PantryStockEntity, PantryStockEntity.StockId> {
    @Query("""
            select entry from PantryStockEntity entry
            join fetch entry.ingredient ingredient
            where entry.pantryId = :pantryId and entry.mergedIntoId is null and entry.quantity > 0
                and ingredient.id in :ingredientIds and (entry.expiryDate is null or entry.expiryDate >= :today)
            """)
    List<PantryStockEntity> findEligibleForCooking(UUID pantryId, List<UUID> ingredientIds, LocalDate today);
}
