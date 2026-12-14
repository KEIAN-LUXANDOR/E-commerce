package com.keianluxandor.backend.returns;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface OrderReturnRepository extends JpaRepository<OrderReturn, UUID> {

    @Query(value = "SELECT nextval('return_number_seq')", nativeQuery = true)
    long nextReturnNumber();

    Page<OrderReturn> findAllByOrderByRequestedAtDesc(Pageable pageable);

    Page<OrderReturn> findByStatusOrderByRequestedAtDesc(OrderReturn.Status status, Pageable pageable);

    List<OrderReturn> findByOrderIdOrderByRequestedAtDesc(UUID orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM OrderReturn r WHERE r.id = :id")
    Optional<OrderReturn> findByIdForUpdate(@Param("id") UUID id);
}
