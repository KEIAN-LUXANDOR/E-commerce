package com.keianluxandor.backend.catalog;

import java.util.UUID;

public record AdminImageResponse(UUID id, String url, String altText, int sortOrder) {

    static AdminImageResponse from(ProductImage image) {
        return new AdminImageResponse(image.getId(), image.getUrl(), image.getAltText(), image.getSortOrder());
    }
}
