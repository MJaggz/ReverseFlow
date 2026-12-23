package com.reserveflow.seats;

import com.reserveflow.events.Event;
import com.reserveflow.reservations.Reservation;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "event_seats")
public class EventSeat {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_id", nullable = false)
    private Event event;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seat_id", nullable = false)
    private Seat seat;

    @Column(name = "price_minor", nullable = false)
    private int priceMinor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SeatAvailabilityState state = SeatAvailabilityState.AVAILABLE;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "current_reservation_id")
    private Reservation currentReservation;

    @Column(name = "hold_expires_at")
    private Instant holdExpiresAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected EventSeat() { }

    public EventSeat(UUID id, Event event, Seat seat, int priceMinor) {
        this.id = id;
        this.event = event;
        this.seat = seat;
        this.priceMinor = priceMinor;
    }

    public UUID getId() { return id; }
    public Event getEvent() { return event; }
    public Seat getSeat() { return seat; }
    public int getPriceMinor() { return priceMinor; }
    public SeatAvailabilityState getState() { return state; }
    public Reservation getCurrentReservation() { return currentReservation; }
    public Instant getHoldExpiresAt() { return holdExpiresAt; }
    public long getVersion() { return version; }

    public void hold(Reservation reservation, Instant expiresAt) {
        this.state = SeatAvailabilityState.HELD;
        this.currentReservation = reservation;
        this.holdExpiresAt = expiresAt;
    }

    public void confirm() {
        this.state = SeatAvailabilityState.CONFIRMED;
        this.holdExpiresAt = null;
    }

    public void release() {
        this.state = SeatAvailabilityState.AVAILABLE;
        this.currentReservation = null;
        this.holdExpiresAt = null;
    }
}
