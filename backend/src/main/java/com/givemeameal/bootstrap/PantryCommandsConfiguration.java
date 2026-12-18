package com.givemeameal.bootstrap;

import com.givemeameal.pantry.application.PantryCommandExecutor;
import com.givemeameal.pantry.application.PantryCommandStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class PantryCommandsConfiguration {
    @Bean
    PantryCommandExecutor pantryCommandExecutor(PantryCommandStore store) {
        return new PantryCommandExecutor(store);
    }
}
