package com.keianluxandor.backend.catalog;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

// A diamond as the admin editor sees it: every status, the stock count, all photos with their ids.
// everOrdered: true once it has been in a paid order (then it can only be archived, not deleted).
public record AdminProductResponse(
        UUID id,
        String slug,
        String name,
        String description,
        ProductStatus status,
        String currency,
        DiamondResponse diamond,
        List<AdminImageResponse> images,
        Variant variant,
        boolean everOrdered,
        Instant createdAt,
        Instant updatedAt) {

    public record Variant(UUID id, String sku, long pricePaise, Long mrpPaise, int stockQuantity, boolean active) {

        static Variant from(ProductVariant v) {
            return v == null ? null
                    : new Variant(v.getId(), v.getSku(), v.getPricePaise(), v.getMrpPaise(), v.getStockQuantity(), v.isActive());
        }
    }
}
