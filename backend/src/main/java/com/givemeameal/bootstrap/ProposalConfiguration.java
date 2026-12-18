package com.givemeameal.bootstrap;

import com.givemeameal.ingredients.application.IngredientCatalog;
import com.givemeameal.pantry.application.StockStore;
import com.givemeameal.proposals.application.ConfirmProposal;
import com.givemeameal.proposals.application.ProposalReview;
import com.givemeameal.proposals.application.ProposalStore;
import java.time.Clock;
import com.givemeameal.proposals.application.ProposalRetention;
import com.givemeameal.pantry.application.PantryCommandStore;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
class ProposalConfiguration {
    @Bean
    RetentionSchedule retentionSchedule(ProposalRetention.Store cleanup, ProposalStore proposals,
                                        PantryCommandStore commands, Clock clock) {
        return new RetentionSchedule(new ProposalRetention(cleanup, proposals, commands, clock));
    }

    record RetentionSchedule(ProposalRetention retention) {
        @Scheduled(fixedDelay = 300_000)
        public void purge() {
            retention.runBatch();
        }
    }
    @Bean
    ProposalReview proposalReview(ProposalStore store, IngredientCatalog ingredients, StockStore stock, Clock clock) {
        return new ProposalReview(store, ingredients, stock, clock);
    }

    @Bean
    ConfirmProposal confirmProposal(ProposalStore store, StockStore stock, Clock clock) {
        return new ConfirmProposal(store, stock, clock);
    }
}
