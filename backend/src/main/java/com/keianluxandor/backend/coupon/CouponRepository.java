package com.keianluxandor.backend.coupon;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CouponRepository extends JpaRepository<Coupon, UUID> {

    Optional<Coupon> findByCode(String code);

    boolean existsByCodeAndIdNot(String code, UUID id);

    boolean existsByCode(String code);

    List<Coupon> findAllByOrderByCreatedAtDesc();
}
