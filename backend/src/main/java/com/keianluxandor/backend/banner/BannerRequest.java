package com.keianluxandor.backend.banner;

import java.time.Instant;

import com.keianluxandor.backend.catalog.DiamondGrades;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Admin: create or change a banner. ctaHref: a page on this site ("/diamonds/lab-grown") or an https:// link.
public record BannerRequest(
        @NotBlank(message = "Title is required") @Size(max = 120, message = "Title must be at most 120 characters")
        String title,
        @Size(max = 300, message = "Text must be at most 300 characters")
        String text,
        @NotBlank(message = "Button text is required") @Size(max = 40, message = "Button text must be at most 40 characters")
        String ctaLabel,
        @NotBlank(message = "Button link is required") @Size(max = 500, message = "Button link is too long")
        @Pattern(regexp = "^(/|https://)\\S*$", message = "Button link must start with / or https://")
        String ctaHref,
        @Size(max = 1000, message = "Image link is too long")
        @Pattern(regexp = "^https://\\S+$", message = "Image link must start with https://")
        String imageUrl,
        DiamondGrades.Shape shape,
        @NotNull(message = "Start date is required") Instant startsAt,
        @NotNull(message = "End date is required") Instant endsAt,
        Integer sortOrder,
        Boolean active) {

    public BannerRequest {
        imageUrl = (imageUrl == null || imageUrl.isBlank()) ? null : imageUrl.trim();
    }
}
