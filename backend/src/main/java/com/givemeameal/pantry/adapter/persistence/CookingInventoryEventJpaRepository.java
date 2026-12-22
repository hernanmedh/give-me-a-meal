package com.givemeameal.pantry.adapter.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface CookingInventoryEventJpaRepository extends JpaRepository<CookingInventoryEventEntity, UUID> {}
