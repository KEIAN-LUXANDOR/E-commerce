package com.keianluxandor.backend.catalog;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public record DiamondResponse(
        DiamondGrades.Origin origin,
        DiamondGrades.Shape shape,
        BigDecimal carat,
        DiamondGrades.Color color,
        DiamondGrades.Clarity clarity,
        DiamondGrades.Cut cut,
        DiamondGrades.Finish polish,
        DiamondGrades.Finish symmetry,
        DiamondGrades.Fluorescence fluorescence,
        DiamondGrades.Lab lab,
        boolean quickShip,
        String certificateNumber,
        String verifyUrl,
        String growthType,
        BigDecimal lengthMm,
        BigDecimal widthMm,
        BigDecimal depthMm,
        BigDecimal lwRatio,
        BigDecimal tablePct,
        BigDecimal depthPct,
        String videoUrl,
        String certificateUrl,
        boolean laserInscription,
        String girdle,
        String culet) {

    static DiamondResponse from(DiamondDetails d) {
        return new DiamondResponse(
                d.getOrigin(),
                d.getShape(),
                d.getCarat(),
                d.getColor(),
                d.getClarity(),
                d.getCut(),
                d.getPolish(),
                d.getSymmetry(),
                d.getFluorescence(),
                d.getLab(),
                d.isQuickShip(),
                d.getCertificateNumber(),
                verifyUrl(d.getLab(), d.getCertificateNumber()),
                d.getGrowthType(),
                d.getLengthMm(),
                d.getWidthMm(),
                d.getDepthMm(),
                lengthToWidth(d.getLengthMm(), d.getWidthMm()),
                d.getTablePct(),
                d.getDepthPct(),
                d.getVideoUrl(),
                d.getCertificateUrl(),
                d.isLaserInscription(),
                d.getGirdle(),
                d.getCulet());
    }

    // The lab's official page showing this diamond's report, e.g.
    // https://www.igi.org/Verify-Your-Report/?r=789614317
    // No certificate number (or a lab without direct links) = no link, so the website hides the button.
    static String verifyUrl(DiamondGrades.Lab lab, String certificateNumber) {
        if (lab == null || certificateNumber == null || certificateNumber.isBlank()) {
            return null;
        }
        String number = URLEncoder.encode(certificateNumber.trim(), StandardCharsets.UTF_8);
        return switch (lab) {
            case IGI -> "https://www.igi.org/Verify-Your-Report/?r=" + number;
            case GIA -> "https://www.gia.edu/report-check?reportno=" + number;
            case HRD -> null;
        };
    }

    // L/W ratio, e.g. 7.84 / 5.62 = 1.40
    private static BigDecimal lengthToWidth(BigDecimal length, BigDecimal width) {
        if (length == null || width == null || width.signum() == 0) {
            return null;
        }
        return length.divide(width, 2, RoundingMode.HALF_UP);
    }
}