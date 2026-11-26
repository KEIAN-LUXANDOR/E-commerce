package com.keianluxandor.backend.delivery;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryRuleRepository extends JpaRepository<DeliveryRule, UUID> {

    List<DeliveryRule> findByCountryCode(String countryCode);
}
