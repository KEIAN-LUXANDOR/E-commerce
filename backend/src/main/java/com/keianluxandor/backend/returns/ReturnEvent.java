package com.keianluxandor.backend.returns;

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

@Entity
@Table(name = "return_events")
public class ReturnEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "return_id", nullable = false, updatable = false)
    private UUID returnId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private OrderReturn.Status status;

    @Column(name = "actor_name", length = 100, updatable = false)
    private String actorName;

    @Column(length = 500, updatable = false)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReturnEvent() {
    }

    ReturnEvent(UUID returnId, OrderReturn.Status status, String actorName, String note) {
        this.returnId = returnId;
        this.status = status;
        this.actorName = actorName;
        this.note = note == null || note.isBlank() ? null : (note.length() <= 500 ? note.trim() : note.trim().substring(0, 500));
    }

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public OrderReturn.Status getStatus() { return status; }
    public String getActorName() { return actorName; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
