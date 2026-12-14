package com.keianluxandor.backend.newsletter;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

// Someone who signed up for the newsletter. Mails go only to CONFIRMED subscribers (double opt-in).
@Entity
@Table(name = "newsletter_subscribers")
public class NewsletterSubscriber {

    public enum Status { PENDING, CONFIRMED, UNSUBSCRIBED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 255)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;

    @Column(name = "confirm_token_hash", length = 64)
    private String confirmTokenHash;

    @Column(name = "unsubscribe_token", nullable = false, length = 64)
    private String unsubscribeToken;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "unsubscribed_at")
    private Instant unsubscribedAt;

    protected NewsletterSubscriber() {
    }

    NewsletterSubscriber(String email, String confirmTokenHash, String unsubscribeToken) {
        this.email = email;
        this.status = Status.PENDING;
        this.confirmTokenHash = confirmTokenHash;
        this.unsubscribeToken = unsubscribeToken;
    }

    // Signed up again: wait for a new confirmation
    void restart(String confirmTokenHash) {
        this.status = Status.PENDING;
        this.confirmTokenHash = confirmTokenHash;
        this.unsubscribedAt = null;
    }

    void confirm() {
        this.status = Status.CONFIRMED;
        this.confirmTokenHash = null;
        this.confirmedAt = Instant.now();
    }

    void unsubscribe() {
        this.status = Status.UNSUBSCRIBED;
        this.confirmTokenHash = null;
        this.unsubscribedAt = Instant.now();
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public String getEmail() { return email; }
    public Status getStatus() { return status; }
    public String getUnsubscribeToken() { return unsubscribeToken; }
    public Instant getCreatedAt() { return createdAt; }
}
