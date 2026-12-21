package com.givemeameal.recipes.adapter.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface RecipeJpaRepository extends JpaRepository<RecipeEntity, UUID> {
    // Fetch ingredients and their display names together. Steps are read only for recipe details.
    @Query("""
            select r from RecipeEntity r
            join fetch r.ingredients req
            join fetch req.ingredient
            where r.published = true
            order by lower(r.title), r.id, req.position
            """)
    List<RecipeEntity> listPublished();

    @Query("""
            select r from RecipeEntity r
            left join fetch r.ingredients req
            left join fetch req.ingredient
            where r.published = true and r.id = :id
            order by req.position
            """)
    Optional<RecipeEntity> findPublished(UUID id);
}
