package com.keianluxandor.backend.enquiry;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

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

// A viewing request, a question about a diamond, or a general enquiry
@Entity
@Table(name = "enquiries")
public class Enquiry {

    public enum Type { CONTACT, VIEWING, DIAMOND_QUESTION }

    public enum Status { NEW, IN_PROGRESS, DONE }

    public enum PreferredTime { MORNING, AFTERNOON, EVENING }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id")
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Type type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "full_name", nullable = false, length = 100)
    private String fullName;

    @Column(nullable = false, length = 255)
    private String email;

    @Column(nullable = false, length = 25)
    private String phone;

    @Column(nullable = false, length = 5000)
    private String message;

    @Column(name = "product_slug", length = 200)
    private String productSlug;

    @Column(name = "preferred_date")
    private LocalDate preferredDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_time", length = 10)
    private PreferredTime preferredTime;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Enquiry() {
    }

    Enquiry(UUID userId, EnquiryRequest r) {
        this.userId = userId;
        this.type = r.type();
        this.status = Status.NEW;
        this.fullName = r.fullName();
        this.email = r.email();
        this.phone = r.phone();
        this.message = r.message();
        this.productSlug = r.productSlug();
        this.preferredDate = r.preferredDate();
        this.preferredTime = r.preferredTime();
    }

    void changeStatus(Status status) {
        this.status = status;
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
    public UUID getUserId() { return userId; }
    public Type getType() { return type; }
    public Status getStatus() { return status; }
    public String getFullName() { return fullName; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }
    public String getMessage() { return message; }
    public String getProductSlug() { return productSlug; }
    public LocalDate getPreferredDate() { return preferredDate; }
    public PreferredTime getPreferredTime() { return preferredTime; }
    public Instant getCreatedAt() { return createdAt; }
}
