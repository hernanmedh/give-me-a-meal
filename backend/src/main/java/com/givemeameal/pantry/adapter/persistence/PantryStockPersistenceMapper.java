package com.givemeameal.pantry.adapter.persistence;

import com.givemeameal.pantry.domain.Quantity;
import com.givemeameal.pantry.domain.StockEntry;
import com.givemeameal.pantry.domain.StockEntry.Key;
import java.math.BigDecimal;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
interface PantryStockPersistenceMapper {
    List<StockEntry> toEntries(List<PantryStockEntity> entities);

    @Mapping(target = "ingredientName", source = "ingredient.displayName")
    @Mapping(target = "key", source = "entity")
    @Mapping(target = "add", ignore = true)
    StockEntry toEntry(PantryStockEntity entity);

    @Mapping(target = "ingredientId", source = "ingredient.id")
    Key toKey(PantryStockEntity entity);

    default Quantity toQuantity(BigDecimal value) {
        return new Quantity(value);
    }
}
