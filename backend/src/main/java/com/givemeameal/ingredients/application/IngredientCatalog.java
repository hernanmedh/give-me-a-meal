package com.givemeameal.ingredients.application;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

public class IngredientCatalog {
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private final IngredientStore store;

    public IngredientCatalog(IngredientStore store) {
        this.store = store;
    }

    public Resolution resolve(UUID pantryId, String name) {
        return resolveNormalized(pantryId, normalize(name));
    }

    public Optional<Ingredient> findVisible(UUID pantryId, UUID id) {
        return store.findVisible(pantryId, id);
    }

    private Resolution resolveNormalized(UUID pantryId, String normalized) {
        var candidates = store.findByName(pantryId, normalized);
        Status status = switch (candidates.size()) {
            case 0 -> Status.UNKNOWN;
            case 1 -> Status.MATCHED;
            default -> Status.AMBIGUOUS;
        };
        return new Resolution(status, List.copyOf(candidates));
    }

    // The caller must hold the owner-scoped pantry write lock.
    public Ingredient createPrivate(UUID pantryId, String name) {
        String normalized = normalize(name);
        var existing = resolveNormalized(pantryId, normalized);
        if (existing.status() != Status.UNKNOWN) {
            throw new IngredientAlreadyKnown(existing);
        }
        return store.insertPrivate(pantryId, name.strip(), normalized);
    }

    public static String normalize(String name) {
        if (name == null) {
            throw new IllegalArgumentException("Ingredient name is required");
        }
        String normalized = WHITESPACE.matcher(Normalizer.normalize(name, Normalizer.Form.NFKC))
                .replaceAll(" ").strip().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException("Ingredient name is required");
        }
        return normalized;
    }

    public enum Status { MATCHED, AMBIGUOUS, UNKNOWN }

    public record Ingredient(UUID id, String name) {}
    public record Resolution(Status status, List<Ingredient> candidates) {}

    public static final class IngredientAlreadyKnown extends RuntimeException {
        private final Resolution resolution;

        public IngredientAlreadyKnown(Resolution resolution) {
            this.resolution = resolution;
        }

        public Resolution resolution() {
            return resolution;
        }
    }
}
