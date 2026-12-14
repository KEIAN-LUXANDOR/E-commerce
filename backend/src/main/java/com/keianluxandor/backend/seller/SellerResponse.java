package com.keianluxandor.backend.seller;

import java.time.Instant;
import java.util.UUID;

import com.keianluxandor.backend.user.User;

// What the seller (and later the admin) sees. Never contains the password or its hash.
public record SellerResponse(
        UUID id,
        String email,
        String fullName,
        boolean emailVerified,
        String businessName,
        String phone,
        String country,
        String city,
        String gstNumber,
        String website,
        String about,
        SellerStatus status,
        String reviewNote,
        Instant appliedAt,
        Instant reviewedAt
) {
    public static SellerResponse from(User user, SellerProfile profile) {
        return new SellerResponse(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                user.isEmailVerified(),
                profile.getBusinessName(),
                profile.getContactPhone(),
                profile.getCountry(),
                profile.getCity(),
                profile.getGstNumber(),
                profile.getWebsite(),
                profile.getAbout(),
                profile.getStatus(),
                profile.getReviewNote(),
                profile.getCreatedAt(),
                profile.getReviewedAt()
        );
    }
}