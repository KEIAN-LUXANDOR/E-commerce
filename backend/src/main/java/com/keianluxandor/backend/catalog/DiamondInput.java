package com.keianluxandor.backend.catalog;

import java.math.BigDecimal;
import java.util.Locale;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

// Grades the admin enters for a diamond. Limits match the CHECK rules in V9, V14 and V21.
public record DiamondInput(
        @NotNull(message = "Origin is required") DiamondGrades.Origin origin,
        @NotNull(message = "Shape is required") DiamondGrades.Shape shape,

        @NotNull(message = "Carat is required")
        @DecimalMin(value = "0.01", message = "Carat must be at least 0.01")
        @DecimalMax(value = "50", message = "Carat must be at most 50")
        @Digits(integer = 3, fraction = 2, message = "Carat has at most 2 decimals")
        BigDecimal carat,

        @NotNull(message = "Colour is required") DiamondGrades.Color color,
        @NotNull(message = "Clarity is required") DiamondGrades.Clarity clarity,
        DiamondGrades.Cut cut,                       // empty for most fancy shapes ("not graded")
        @NotNull(message = "Polish is required") DiamondGrades.Finish polish,
        @NotNull(message = "Symmetry is required") DiamondGrades.Finish symmetry,
        @NotNull(message = "Fluorescence is required") DiamondGrades.Fluorescence fluorescence,
        @NotNull(message = "Lab is required") DiamondGrades.Lab lab,
        Boolean quickShip,

        @Pattern(regexp = "^[A-Z0-9]{5,20}$", message = "Report number: 5-20 letters or digits")
        String certificateNumber,

        @Size(max = 1000, message = "Certificate link is too long")
        @Pattern(regexp = "^https://\\S+$", message = "Certificate link must start with https://")
        String certificateUrl,

        Boolean laserInscription,

        @Pattern(regexp = "^(HPHT|CVD)$", message = "Growth type is HPHT or CVD")
        String growthType,

        @DecimalMin(value = "0.01", message = "Length must be more than 0") @DecimalMax(value = "99.99", message = "Length is too large")
        BigDecimal lengthMm,
        @DecimalMin(value = "0.01", message = "Width must be more than 0") @DecimalMax(value = "99.99", message = "Width is too large")
        BigDecimal widthMm,
        @DecimalMin(value = "0.01", message = "Depth must be more than 0") @DecimalMax(value = "99.99", message = "Depth is too large")
        BigDecimal depthMm,
        @DecimalMin(value = "0.1", message = "Table % must be more than 0") @DecimalMax(value = "99.9", message = "Table % must be under 100")
        BigDecimal tablePct,
        @DecimalMin(value = "0.1", message = "Depth % must be more than 0") @DecimalMax(value = "99.9", message = "Depth % must be under 100")
        BigDecimal depthPct,

        @Size(max = 60, message = "Girdle must be at most 60 characters") String girdle,
        @Size(max = 30, message = "Culet must be at most 30 characters") String culet,

        @Size(max = 1000, message = "Video link is too long")
        @Pattern(regexp = "^https://\\S+$", message = "Video link must start with https://")
        String videoUrl) {

    public DiamondInput {
        certificateNumber = blankToNull(certificateNumber == null ? null
                : certificateNumber.replaceAll("\\s", "").toUpperCase(Locale.ROOT));
        certificateUrl = blankToNull(certificateUrl);
        growthType = blankToNull(growthType == null ? null : growthType.toUpperCase(Locale.ROOT));
        girdle = blankToNull(girdle);
        culet = blankToNull(culet);
        videoUrl = blankToNull(videoUrl);
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
