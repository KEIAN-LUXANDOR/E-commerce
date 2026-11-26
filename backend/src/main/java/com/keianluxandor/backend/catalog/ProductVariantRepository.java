package com.keianluxandor.backend.catalog;

import java.util.Collection;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, UUID> {

    List<ProductVariant> findByProductIdAndActiveTrueOrderBySortOrderAsc(UUID productId);

    // Admin: every variant, switched off ones included
    List<ProductVariant> findByProductIdOrderBySortOrderAsc(UUID productId);

    List<ProductVariant> findByProductIdInOrderBySortOrderAsc(Collection<UUID> productIds);

    Optional<ProductVariant> findBySkuIgnoreCase(String sku);

    List<ProductVariant> findByProductIdInAndActiveTrueOrderBySortOrderAsc(Collection<UUID> productIds);
}