package com.givemeameal.identity.adapter.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "pantry_owner")
@Immutable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PantryOwnerEntity {
    @Id
    private UUID id;
    private String issuer;
    private String subject;
}
