package com.keianluxandor.backend.catalog;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Admin: create or change a diamond. Prices are in cents of the store currency.
public record AdminProductRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 200, message = "Name must be at most 200 characters")
        String name,

        // Optional: made from the name when empty
        @Size(max = 200, message = "Slug must be at most 200 characters")
        @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "Slug: lowercase letters, digits and single dashes")
        String slug,

        @Size(max = 5000, message = "Description must be at most 5000 characters")
        String description,

        @NotNull(message = "Status is required")
        ProductStatus status,

        @NotBlank(message = "SKU is required")
        @Size(max = 100, message = "SKU must be at most 100 characters")
        @Pattern(regexp = "^[A-Za-z0-9._-]+$", message = "SKU: letters, digits, dot, dash or underscore")
        String sku,

        @Min(value = 100, message = "Price must be at least 1.00")
        long pricePaise,

        @Min(value = 100, message = "Compare-at price must be at least 1.00")
        Long mrpPaise,

        @Min(value = 0, message = "Stock can't be negative")
        @Max(value = 1000, message = "Stock is too large")
        int stockQuantity,

        @NotNull(message = "Diamond grades are required")
        @Valid
        DiamondInput diamond) {

    public AdminProductRequest {
        name = name == null ? null : name.trim();
        slug = (slug == null || slug.isBlank()) ? null : slug.trim();
        description = (description == null || description.isBlank()) ? null : description.trim();
        sku = sku == null ? null : sku.trim();
    }
}
