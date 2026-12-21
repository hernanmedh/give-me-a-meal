# GiveMeAMeal backend class diagrams

The backend is one Spring application. The diagrams show the main classes and dependencies for identity, ingredients, pantry inventory, grocery proposals, and recipes. An arrow points from the caller to its dependency. A dashed arrow with a hollow head means an adapter implements a port.

## Controllers and application services

```mermaid
classDiagram
    direction TB

    class PantrySecurityConfig
    class PantryProvisioning
    class PantryOwnership {
        <<interface>>
    }

    class IngredientsController
    class IngredientCatalog

    class StockController
    class StockHistoryController
    class AddStock
    class AdjustStock
    class StockQuery
    class StockHistoryQuery
    class StockMutations
    class PantryCommandExecutor

    class ProposalController
    class ProposalReview
    class ConfirmProposal
    class ProposalRetention
    class InterpretationPort {
        <<interface>>
    }

    class RecipeController
    class BrowseRecipes
    class CompareRecipeAvailability
    class RecipeCatalogue {
        <<interface>>
    }
    class PantryAvailabilitySnapshot {
        <<interface>>
    }

    PantrySecurityConfig ..> AuthenticatedActor : derives from JWT
    IngredientsController --> PantryProvisioning
    StockController --> PantryProvisioning
    StockHistoryController --> PantryProvisioning
    ProposalController --> PantryProvisioning
    PantryProvisioning --> PantryOwnership
    IngredientsController --> IngredientCatalog
    IngredientsController --> PantryCommandExecutor : private ingredient writes
    StockController --> PantryCommandExecutor : wraps stock writes
    StockController --> AddStock
    StockController --> AdjustStock
    StockController --> StockQuery
    StockHistoryController --> StockHistoryQuery
    AddStock --> IngredientCatalog
    AdjustStock --> IngredientCatalog
    AddStock --> StockMutations
    AdjustStock --> StockMutations
    ProposalController --> PantryCommandExecutor : wraps proposal writes
    ProposalController --> InterpretationPort : extract candidates
    ProposalController --> ProposalReview
    ProposalController --> ConfirmProposal
    ProposalReview --> IngredientCatalog
    ConfirmProposal --> StockMutations
    RecipeController --> BrowseRecipes
    RecipeController --> RecipeCatalogue : recipe details
    RecipeController --> CompareRecipeAvailability
    BrowseRecipes --> RecipeCatalogue
    BrowseRecipes --> CompareRecipeAvailability : loads owner stock for ranking
    CompareRecipeAvailability --> PantryOwnership : read-only lookup
    CompareRecipeAvailability --> PantryAvailabilitySnapshot
```

`PantrySecurityConfig` validates the bearer JWT for all of these REST routes. Controllers that already work with a provisioned pantry use `PantryProvisioning`. Recipe comparison uses a read-only owner lookup. The proposal controller calls the interpretation provider before it enters the draft write transaction. Confirming a proposal applies its stock changes and inventory events in one pantry transaction.

## Domain rules, persistence, and provider ports

```mermaid
classDiagram
    direction LR

    class PantryOwnership {
        <<interface>>
    }
    class IngredientStore {
        <<interface>>
    }
    class PantryCommandStore {
        <<interface>>
    }
    class StockStore {
        <<interface>>
    }
    class HistoryStore["StockHistoryQuery.Store"] {
        <<interface>>
    }
    class ProposalStore {
        <<interface>>
    }
    class RetentionStore["ProposalRetention.Store"] {
        <<interface>>
    }
    class InterpretationPort {
        <<interface>>
    }
    class RecipeCatalogue {
        <<interface>>
    }
    class PantryAvailabilitySnapshot {
        <<interface>>
    }

    PantryProvisioning --> PantryOwnership
    PostgresPantryOwnership ..|> PantryOwnership
    IngredientCatalog --> IngredientStore
    PostgresIngredientStore ..|> IngredientStore
    PantryCommandExecutor --> PantryCommandStore
    PostgresPantryCommandStore ..|> PantryCommandStore
    StockMutations --> StockStore
    StockMutations --> StockAdjustment
    AdjustStock --> StockAdjustment : set and correct
    StockQuery --> StockStore
    PostgresStockStore ..|> StockStore
    StockAdjustment ..> StockEntry
    StockEntry ..> Quantity
    StockHistoryQuery --> HistoryStore
    StockHistoryRepository ..|> HistoryStore

    ProposalReview --> ProposalStore
    ProposalReview --> StockStore
    ConfirmProposal --> ProposalStore
    ConfirmProposal --> StockStore
    ConfirmProposal --> ProposalLifecycle
    ProposalRetention --> RetentionStore
    ProposalRetention --> ProposalStore
    ProposalRetention --> PantryCommandStore
    ProposalRepository ..|> ProposalStore
    ProposalRepository ..|> RetentionStore
    OpenAiInterpretationAdapter ..|> InterpretationPort

    BrowseRecipes --> RecipeAvailability : evaluates coverage
    CompareRecipeAvailability --> RecipeAvailability
    RecipeAvailability ..> Recipe : reads requirements
    PostgresPantryAvailabilitySnapshot ..|> PantryAvailabilitySnapshot
    PostgresRecipeCatalogue ..|> RecipeCatalogue
    PostgresRecipeCatalogue --> RecipeJpaRepository
    PostgresRecipeCatalogue --> RecipePersistenceMapper
    RecipeJpaRepository --> RecipeEntity
    RecipePersistenceMapper ..> Recipe : maps domain values
```

The `Postgres*` adapters, `StockHistoryRepository`, and `ProposalRepository` persist application data in PostgreSQL. `PostgresRecipeCatalogue` goes through Spring Data JPA and MapStruct. The other persistence adapters shown use Spring JDBC. `OpenAiInterpretationAdapter` is the proposal module's external provider adapter. Recipe ranking and pantry comparison run inside the application.

The diagrams focus on the main dependencies. Spring configuration, request and response models, exception handlers, and nested records are omitted for readability. See [ADR-007](recipe-catalogue-persistence.md) for the recipe entity mappings and the list request sequence.
