package com.reserveflow.reservations;

import com.reserveflow.auth.User;
import com.reserveflow.events.Event;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservations")
public class Reservation {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ReservationStatus status;

    @Column(name = "hold_expires_at")
    private Instant holdExpiresAt;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "confirmation_reference", unique = true, length = 64)
    private String confirmationReference;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Reservation() { }

    public Reservation(UUID id, User user, Event event, ReservationStatus status, Instant holdExpiresAt) {
        this.id = id;
        this.user = user;
        this.event = event;
        this.status = status;
        this.holdExpiresAt = holdExpiresAt;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public User getUser() { return user; }
    public Event getEvent() { return event; }
    public ReservationStatus getStatus() { return status; }
    public Instant getHoldExpiresAt() { return holdExpiresAt; }
    public Instant getConfirmedAt() { return confirmedAt; }
    public Instant getCancelledAt() { return cancelledAt; }
    public String getConfirmationReference() { return confirmationReference; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void confirm(String reference, Instant confirmedAt) {
        if (this.status != ReservationStatus.HELD) {
            throw new IllegalStateException("Only a held reservation can be confirmed");
        }
        this.status = ReservationStatus.CONFIRMED;
        this.confirmationReference = reference;
        this.confirmedAt = confirmedAt;
        this.holdExpiresAt = null;
        this.updatedAt = confirmedAt;
    }

    public void cancel(Instant cancelledAt) {
        if (this.status != ReservationStatus.HELD && this.status != ReservationStatus.CONFIRMED) {
            throw new IllegalStateException("Only an active reservation can be cancelled");
        }
        this.status = ReservationStatus.CANCELLED;
        this.cancelledAt = cancelledAt;
        this.holdExpiresAt = null;
        this.updatedAt = cancelledAt;
    }

    public void expire(Instant expiredAt) {
        if (this.status != ReservationStatus.HELD) {
            throw new IllegalStateException("Only a held reservation can expire");
        }
        this.status = ReservationStatus.EXPIRED;
        this.holdExpiresAt = null;
        this.updatedAt = expiredAt;
    }
}
