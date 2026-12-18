package com.givemeameal.bootstrap;

import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.ingredients.application.IngredientStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class IngredientConfiguration {
    @Bean
    IngredientCatalog ingredientCatalog(IngredientStore store) {
        return new IngredientCatalog(store);
    }
}
