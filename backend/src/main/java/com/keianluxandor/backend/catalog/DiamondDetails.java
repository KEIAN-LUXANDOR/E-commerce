package com.keianluxandor.backend.catalog;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "diamond_details")
public class DiamondDetails {

    // Same id as the product (one diamond row per product)
    @Id
    @Column(name = "product_id")
    private UUID productId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DiamondGrades.Origin origin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DiamondGrades.Shape shape;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal carat;

    // ---- Colour (V20): a white grade OR a fancy colour ----

    @Enumerated(EnumType.STRING)
    @Column(name = "color_type", nullable = false, length = 5)
    private DiamondGrades.ColorType colorType;

    // White diamonds only (D, E ... W_X, Y_Z). Empty for fancy-colour diamonds.
    @Enumerated(EnumType.STRING)
    @Column(length = 3)
    private DiamondGrades.Color color;

    // Fancy-colour diamonds only, e.g. PINK
    @Enumerated(EnumType.STRING)
    @Column(name = "fancy_color", length = 10)
    private DiamondGrades.FancyColor fancyColor;

    // Fancy-colour diamonds only, e.g. FANCY_VIVID
    @Enumerated(EnumType.STRING)
    @Column(name = "fancy_intensity", length = 15)
    private DiamondGrades.FancyIntensity fancyIntensity;

    // Optional secondary tint, e.g. "Pinkish" in "Fancy Vivid Pinkish Orange"
    @Column(name = "fancy_overtone", length = 30)
    private String fancyOvertone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 4)
    private DiamondGrades.Clarity clarity;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private DiamondGrades.Cut cut;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DiamondGrades.Finish polish;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private DiamondGrades.Finish symmetry;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private DiamondGrades.Fluorescence fluorescence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 5)
    private DiamondGrades.Lab lab;

    @Column(name = "quick_ship", nullable = false)
    private boolean quickShip;

    // ---- V14: certificate, measurements, growth type, 360 video (all optional) ----

    @Column(name = "certificate_number", length = 20)
    private String certificateNumber;

    // HPHT or CVD for lab-grown diamonds
    @Column(name = "growth_type", length = 10)
    private String growthType;

    @Column(name = "length_mm", precision = 5, scale = 2)
    private BigDecimal lengthMm;

    @Column(name = "width_mm", precision = 5, scale = 2)
    private BigDecimal widthMm;

    @Column(name = "depth_mm", precision = 5, scale = 2)
    private BigDecimal depthMm;

    @Column(name = "table_pct", precision = 4, scale = 1)
    private BigDecimal tablePct;

    @Column(name = "depth_pct", precision = 4, scale = 1)
    private BigDecimal depthPct;

    // 360 viewer page or video of this stone
    @Column(name = "video_url", length = 1000)
    private String videoUrl;

    protected DiamondDetails() {
    }

    public UUID getProductId() { return productId; }
    public DiamondGrades.Origin getOrigin() { return origin; }
    public DiamondGrades.Shape getShape() { return shape; }
    public BigDecimal getCarat() { return carat; }
    public DiamondGrades.ColorType getColorType() { return colorType; }
    public DiamondGrades.Color getColor() { return color; }
    public DiamondGrades.FancyColor getFancyColor() { return fancyColor; }
    public DiamondGrades.FancyIntensity getFancyIntensity() { return fancyIntensity; }
    public String getFancyOvertone() { return fancyOvertone; }
    public DiamondGrades.Clarity getClarity() { return clarity; }
    public DiamondGrades.Cut getCut() { return cut; }
    public DiamondGrades.Finish getPolish() { return polish; }
    public DiamondGrades.Finish getSymmetry() { return symmetry; }
    public DiamondGrades.Fluorescence getFluorescence() { return fluorescence; }
    public DiamondGrades.Lab getLab() { return lab; }
    public boolean isQuickShip() { return quickShip; }
    public String getCertificateNumber() { return certificateNumber; }
    public String getGrowthType() { return growthType; }
    public BigDecimal getLengthMm() { return lengthMm; }
    public BigDecimal getWidthMm() { return widthMm; }
    public BigDecimal getDepthMm() { return depthMm; }
    public BigDecimal getTablePct() { return tablePct; }
    public BigDecimal getDepthPct() { return depthPct; }
    public String getVideoUrl() { return videoUrl; }
}