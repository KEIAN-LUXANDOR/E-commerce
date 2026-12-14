package com.keianluxandor.backend.seller;

import jakarta.validation.constraints.Size;

// Body for approve / reject / suspend. The note is shown to the seller (required for reject and suspend).
public record SellerDecisionRequest(
        @Size(max = 500, message = "Note must be at most 500 characters")
        String note
) {
    public SellerDecisionRequest {
        note = (note == null || note.isBlank()) ? null : note.trim();
    }
}