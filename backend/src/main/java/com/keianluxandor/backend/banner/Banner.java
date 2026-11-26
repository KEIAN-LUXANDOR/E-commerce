package com.keianluxandor.backend.banner;

import java.time.Instant;
import java.util.UUID;

import com.keianluxandor.backend.catalog.DiamondGrades;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

// A promotional banner on the home page, shown between startsAt and endsAt while active
@Entity
@Table(name = "banners")
public class Banner {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 300)
    private String text;

    @Column(name = "cta_label", nullable = false, length = 40)
    private String ctaLabel;

    @Column(name = "cta_href", nullable = false, length = 500)
    private String ctaHref;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    // Drawn as placeholder art when there is no image
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private DiamondGrades.Shape shape;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Banner() {
    }

    Banner(BannerRequest request) {
        apply(request);
    }

    void apply(BannerRequest r) {
        this.title = r.title();
        this.text = r.text() == null ? "" : r.text();
        this.ctaLabel = r.ctaLabel();
        this.ctaHref = r.ctaHref();
        this.imageUrl = r.imageUrl();
        this.shape = r.shape();
        this.startsAt = r.startsAt();
        this.endsAt = r.endsAt();
        this.sortOrder = r.sortOrder() == null ? 0 : r.sortOrder();
        this.active = r.active() == null || r.active();
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public String getText() { return text; }
    public String getCtaLabel() { return ctaLabel; }
    public String getCtaHref() { return ctaHref; }
    public String getImageUrl() { return imageUrl; }
    public DiamondGrades.Shape getShape() { return shape; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public int getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
}
