package com.keianluxandor.backend.returns;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnEventRepository extends JpaRepository<ReturnEvent, UUID> {

    List<ReturnEvent> findByReturnIdOrderByCreatedAtAsc(UUID returnId);
}
