package com.givemeameal.identity.adapter.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "pantry")
@Immutable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class PantryOwnershipEntity {
    @Id
    private UUID id;

    @Column(name = "owner_id")
    private UUID ownerId;
}
