package com.keianluxandor.backend.banner;

import java.time.Instant;
import java.util.UUID;

import com.keianluxandor.backend.catalog.DiamondGrades;

public record BannerResponse(
        UUID id,
        String title,
        String text,
        String ctaLabel,
        String ctaHref,
        String imageUrl,
        DiamondGrades.Shape shape,
        Instant startsAt,
        Instant endsAt,
        int sortOrder,
        boolean active) {

    static BannerResponse from(Banner b) {
        return new BannerResponse(b.getId(), b.getTitle(), b.getText(), b.getCtaLabel(), b.getCtaHref(),
                b.getImageUrl(), b.getShape(), b.getStartsAt(), b.getEndsAt(), b.getSortOrder(), b.isActive());
    }
}
