package com.givemeameal.bootstrap;

import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.pantry.application.AddStock;
import com.givemeameal.pantry.application.AdjustStock;
import com.givemeameal.pantry.application.StockHistoryQuery;
import com.givemeameal.pantry.application.StockQuery;
import com.givemeameal.pantry.application.StockStore;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class StockConfiguration {
    @Bean
    Clock pantryClock() {
        return Clock.systemUTC();
    }

    @Bean
    AddStock addStock(IngredientCatalog ingredients, StockStore stock, Clock clock) {
        return new AddStock(ingredients, stock, clock);
    }

    @Bean
    AdjustStock adjustStock(IngredientCatalog ingredients, StockStore stock, Clock clock) {
        return new AdjustStock(ingredients, stock, clock);
    }

    @Bean
    StockQuery stockQuery(StockStore stock, Clock clock) {
        return new StockQuery(stock, clock);
    }
    @Bean
    StockHistoryQuery stockHistoryQuery(StockHistoryQuery.Store store) {
        return new StockHistoryQuery(store);
    }
}
