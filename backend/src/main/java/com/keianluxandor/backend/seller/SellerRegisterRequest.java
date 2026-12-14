package com.keianluxandor.backend.seller;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// No role or status fields on purpose: every seller starts as SELLER + PENDING.
public record SellerRegisterRequest(

        @NotBlank(message = "Email is required")
        @Email(regexp = ".+@.+\\..+", message = "Enter a valid email address")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters")
        String password,

        @NotBlank(message = "Full name is required")
        @Size(max = 100, message = "Full name must be at most 100 characters")
        String fullName,

        @NotBlank(message = "Business name is required")
        @Size(max = 150, message = "Business name must be at most 150 characters")
        String businessName,

        @NotBlank(message = "Phone is required")
        @Pattern(regexp = "^\\+?[0-9][0-9 ()-]{6,23}$",
                 message = "Enter a valid phone number with country code, e.g. +91 98765 43210")
        String phone,

        @NotBlank(message = "Country is required")
        @Pattern(regexp = "^[A-Z]{2}$", message = "Country must be a 2-letter code, e.g. IN")
        String country,

        @Size(max = 100, message = "City must be at most 100 characters")
        String city,

        @Pattern(regexp = "^[0-9]{2}[A-Z0-9]{13}$", message = "Enter a valid 15-character GST number")
        String gstNumber,

        @Size(max = 255, message = "Website must be at most 255 characters")
        @Pattern(regexp = "^https?://\\S+$", message = "Website must start with http:// or https://")
        String website,

        @Size(max = 2000, message = "About must be at most 2000 characters")
        String about
) {
    // Clean the input before validation runs. Empty optional fields become null.
    public SellerRegisterRequest {
        email = (email == null) ? null : email.trim().toLowerCase(Locale.ROOT);
        fullName = (fullName == null) ? null : fullName.trim();
        businessName = (businessName == null) ? null : businessName.trim();
        phone = (phone == null) ? null : phone.trim();
        country = (country == null) ? null : country.trim().toUpperCase(Locale.ROOT);
        city = blankToNull(city);
        gstNumber = (blankToNull(gstNumber) == null) ? null : gstNumber.trim().toUpperCase(Locale.ROOT);
        website = blankToNull(website);
        about = blankToNull(about);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}