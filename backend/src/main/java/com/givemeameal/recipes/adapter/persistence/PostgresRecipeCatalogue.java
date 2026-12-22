package com.givemeameal.recipes.adapter.persistence;

import com.givemeameal.recipes.application.RecipeCatalogue;
import com.givemeameal.recipes.application.ReviewedRecipe;
import com.givemeameal.recipes.domain.Recipe;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
class PostgresRecipeCatalogue implements RecipeCatalogue {
    private final RecipeJpaRepository repository;
    private final RecipePersistenceMapper mapper;

    @Override
    @Transactional(readOnly = true)
    public List<Candidate> listPublished() {
        return repository.listPublished().stream().map(mapper::toCandidate).toList();
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<Recipe> findPublished(UUID id) {
        return repository.findPublished(id).map(mapper::toRecipe);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ReviewedRecipe> findReviewed(UUID id) {
        return repository.findPublished(id).map(entity -> new ReviewedRecipe(
                entity.getId(), entity.getTitle(), entity.getServings(), mapper.toRequirements(entity.getIngredients())));
    }
}
