# ADR-007 — Recipe catalogue persistence and module boundaries

**Status** · Accepted for the recipe catalogue pilot

See the [backend class diagrams](backend-class-diagram.md) for the service-wide view.

## Context

The recipe catalogue previously used Spring JDBC to map SQL results directly into recipe domain records. The project already depended on Spring Data JPA. The catalogue is read-only at runtime, which makes it a contained place to separate database models from domain models and evaluate generated mapping.

## Decision

- Keep `RecipeCatalogue` as the application port. `PostgresRecipeCatalogue` implements it with `RecipeJpaRepository`, which is internal to the persistence adapter. Neither the application nor the domain imports the repository or its mapped types.
- Use adapter-owned JPA models. `RecipeEntity` maps the recipe row, `RecipeRequirementRow` and `RecipeStepRow` map the ordered collections, and `RecipeIngredientRow` supplies the shared ingredient ID and display label. The ingredient mapping does not give the recipe feature an ingredient write path.
- MapStruct converts persistence models into domain values and application results. Lombok supplies getters and protected no-argument constructors for persistence models and constructor injection for the adapter. Domain constructors still validate recipe invariants.
- List queries fetch requirements and ingredient labels in one query. A detail read fetches the same recipe data and loads steps within its read-only transaction. Keeping steps out of the list avoids loading instructions for every recipe and avoids joining both ordered collections in one result.
- Flyway owns the schema and runtime grants. The catalogue uses the existing runtime role with SELECT access. Open EntityManager in View stays disabled, so all mapping finishes before returning to the web layer.
- Keep the pantry snapshot and write transactions on their current JDBC adapters, including per-pantry locking, audit writes, and PostgreSQL stock aggregation. [ADR-006](../../specs/001-pantry-management-mvp/research.md#adr-006--explicit-jdbc-persistence-for-the-pantry-slice) still governs that path.

## Class diagram

```mermaid
classDiagram
    direction LR
    class RecipeController
    class RecipeViews
    class BrowseRecipes
    class CompareRecipeAvailability
    class RecipeCatalogue {
        <<application port>>
        listPublished()
        findPublished(id)
    }
    class PostgresRecipeCatalogue
    class RecipeJpaRepository {
        <<Spring Data repository>>
    }
    class RecipePersistenceMapper {
        <<MapStruct mapper>>
    }
    class RecipeEntity {
        <<JPA entity>>
    }
    class RecipeRequirementRow {
        <<embeddable>>
    }
    class RecipeStepRow {
        <<embeddable>>
    }
    class RecipeIngredientRow {
        <<JPA entity>>
    }
    class PantryOwnership {
        <<identity port>>
    }
    class PantryAvailabilitySnapshot {
        <<pantry port>>
    }
    class Recipe
    class RecipeAvailability

    RecipeController --> RecipeViews : builds responses
    RecipeController --> BrowseRecipes : lists
    RecipeController --> RecipeCatalogue : reads detail
    RecipeController --> CompareRecipeAvailability : compares detail
    BrowseRecipes --> RecipeCatalogue
    BrowseRecipes --> CompareRecipeAvailability : loads owner stock
    BrowseRecipes --> RecipeAvailability : ranks from coverage
    CompareRecipeAvailability --> PantryOwnership
    CompareRecipeAvailability --> PantryAvailabilitySnapshot
    CompareRecipeAvailability --> RecipeAvailability
    PostgresRecipeCatalogue ..|> RecipeCatalogue
    PostgresRecipeCatalogue --> RecipeJpaRepository
    PostgresRecipeCatalogue --> RecipePersistenceMapper
    RecipeJpaRepository --> RecipeEntity
    RecipeEntity *-- RecipeRequirementRow
    RecipeEntity *-- RecipeStepRow
    RecipeRequirementRow --> RecipeIngredientRow
    RecipePersistenceMapper ..> RecipeEntity : reads
    RecipePersistenceMapper ..> Recipe : constructs
```

## Domain class diagram

```mermaid
classDiagram
    direction LR
    class Recipe {
        UUID id
        String title
        int servings
    }
    class Requirement {
        UUID ingredientId
        BigDecimal quantity
        String unit
    }
    class Step {
        int position
        String instruction
    }
    class RecipeAvailability {
        compare(requirements, stock)
    }
    class StockAmount {
        UUID ingredientId
        String unit
        BigDecimal quantity
    }
    class Item {
        UUID ingredientId
        Status status
        BigDecimal shortageQuantity
    }
    Recipe *-- "1..*" Requirement : ordered
    Recipe *-- "1..*" Step : ordered
    RecipeAvailability ..> Requirement : matches ID and unit
    RecipeAvailability ..> StockAmount : reads
    RecipeAvailability ..> Item : calculates
```

`Requirement` and `Step` are records nested in `Recipe`. `StockAmount` and `Item` are records nested in `RecipeAvailability`. They carry domain data and can be created without a persistence session.

## Listing and ranking

```mermaid
sequenceDiagram
    participant Web as RecipeController
    participant Browse as BrowseRecipes
    participant Catalogue as PostgresRecipeCatalogue
    participant JPA as RecipeJpaRepository
    participant Mapper as RecipePersistenceMapper
    participant Pantry as CompareRecipeAvailability
    participant DB as PostgreSQL

    Web->>Browse: list(authenticated actor)
    Browse->>Catalogue: listPublished()
    Catalogue->>JPA: listPublished()
    JPA->>DB: Read published recipes and ingredient requirements
    DB-->>JPA: Catalogue rows
    Catalogue->>Mapper: Convert rows to catalogue candidates
    Catalogue-->>Browse: Candidates in title order
    Browse->>Pantry: stock(actor, ingredient IDs)
    Pantry->>DB: Resolve owner and fetch eligible stock through ports
    Pantry-->>Browse: Owner-scoped stock amounts
    Browse-->>Web: Candidates ranked by pantry coverage
    Web-->>Web: Create the catalogue response
```

A detail request maps the ordered recipe steps inside the persistence adapter. The comparison endpoint remains independent, so the client can show recipe instructions when pantry data is temporarily unavailable.

## Trade-offs and verification

The JPA collections are lazy by default, made explicit on `RecipeEntity`. Loading an entity does not by itself request both collections. The catalogue's two repository methods explicitly join the requirements and their ingredient labels, because both responses need that data. Detail mapping accesses steps for the selected recipe in a separate read. An entity graph could express a per-query fetch plan, but would still request its named associations. The explicit fetch joins make the list's intended SQL shape visible and keep steps out of it.

Keeping JDBC for the catalogue and adding row DTOs would also isolate the domain with less ORM configuration. The JPA pilot exercises the repository conventions with two bounded read paths and leaves complex pantry SQL in place. A whole-backend migration would combine that learning with changes to lock ordering, event writes, and runtime privileges.

Run the existing backend check to exercise generated code, architecture boundaries, real PostgreSQL reads with the restricted runtime role, migration compatibility, and the pantry regression suites. See the [recipe REST contract](../../specs/002-recipe-catalogue/contracts/rest.md) and [validation guide](../../specs/002-recipe-catalogue/quickstart.md).

References: [Spring Boot SQL data access](https://docs.spring.io/spring-boot/4.1/reference/data/sql.html) · [MapStruct and Lombok](https://mapstruct.org/documentation/stable/reference/html/#lombok).
