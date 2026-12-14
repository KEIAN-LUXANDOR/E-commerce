package com.keianluxandor.backend.enquiry;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record EnquiryResponse(
        UUID id,
        Enquiry.Type type,
        Enquiry.Status status,
        String fullName,
        String email,
        String phone,
        String message,
        String productSlug,
        LocalDate preferredDate,
        Enquiry.PreferredTime preferredTime,
        Instant createdAt) {

    static EnquiryResponse from(Enquiry e) {
        return new EnquiryResponse(e.getId(), e.getType(), e.getStatus(), e.getFullName(), e.getEmail(),
                e.getPhone(), e.getMessage(), e.getProductSlug(), e.getPreferredDate(), e.getPreferredTime(),
                e.getCreatedAt());
    }
}
