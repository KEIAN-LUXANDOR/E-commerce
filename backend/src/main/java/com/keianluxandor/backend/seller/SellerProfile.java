package com.keianluxandor.backend.seller;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

// The business details of a seller and the admin's decision. Same id as the seller's user account.
@Entity
@Table(name = "seller_profiles")
public class SellerProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "business_name", nullable = false, length = 150)
    private String businessName;

    @Column(name = "contact_phone", nullable = false, length = 25)
    private String contactPhone;

    @Column(nullable = false, length = 2)
    private String country;

    @Column(length = 100)
    private String city;

    @Column(name = "gst_number", length = 15)
    private String gstNumber;

    @Column(length = 255)
    private String website;

    @Column(length = 2000)
    private String about;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SellerStatus status = SellerStatus.PENDING;

    @Column(name = "review_note", length = 500)
    private String reviewNote;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SellerProfile() {
    }

    // New applications always start as PENDING
    public SellerProfile(UUID userId, String businessName, String contactPhone, String country,
                         String city, String gstNumber, String website, String about) {
        this.userId = userId;
        this.businessName = businessName;
        this.contactPhone = contactPhone;
        this.country = country;
        this.city = city;
        this.gstNumber = gstNumber;
        this.website = website;
        this.about = about;
    }

    // The admin's decision (APPROVED, REJECTED or SUSPENDED), who made it, and an optional note for the seller
    public void review(SellerStatus newStatus, UUID adminId, String note) {
        this.status = newStatus;
        this.reviewNote = note;
        this.reviewedBy = adminId;
        this.reviewedAt = Instant.now();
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

    public UUID getUserId() { return userId; }
    public String getBusinessName() { return businessName; }
    public String getContactPhone() { return contactPhone; }
    public String getCountry() { return country; }
    public String getCity() { return city; }
    public String getGstNumber() { return gstNumber; }
    public String getWebsite() { return website; }
    public String getAbout() { return about; }
    public SellerStatus getStatus() { return status; }
    public String getReviewNote() { return reviewNote; }
    public UUID getReviewedBy() { return reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}