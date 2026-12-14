package com.keianluxandor.backend.enquiry;

import java.time.LocalDate;
import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// What the "Book a viewing" and "Ask about this diamond" forms send. Phone: any country.
public record EnquiryRequest(
        @NotNull(message = "Type is required")
        Enquiry.Type type,

        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "Name must be at most 100 characters")
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(regexp = ".+@.+\\..+", message = "Enter a valid email address")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @NotBlank(message = "Phone is required")
        @Pattern(regexp = "^\\+?[0-9][0-9 ()-]{5,22}[0-9]$", message = "Enter a valid phone number")
        String phone,

        @NotBlank(message = "Message is required")
        @Size(max = 5000, message = "Message must be at most 5000 characters")
        String message,

        @Size(max = 200, message = "Diamond link is too long")
        String productSlug,

        LocalDate preferredDate,

        Enquiry.PreferredTime preferredTime) {

    public EnquiryRequest {
        fullName = fullName == null ? null : fullName.replaceAll("[\\r\\n]+", " ").trim();
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
        phone = phone == null ? null : phone.trim();
        message = message == null ? null : message.trim();
        productSlug = (productSlug == null || productSlug.isBlank()) ? null : productSlug.trim();
    }
}
