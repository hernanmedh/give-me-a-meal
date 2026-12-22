package com.givemeameal.ingredients.adapter.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "ingredient")
@Immutable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IngredientReferenceEntity {
    @Id
    private UUID id;

    @Column(name = "display_name")
    private String displayName;
}
