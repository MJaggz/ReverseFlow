package com.reserveflow.reservations;

import com.reserveflow.seats.EventSeat;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservation_items")
public class ReservationItem {
    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "event_seat_id", nullable = false)
    private EventSeat eventSeat;

    @Column(name = "price_minor", nullable = false)
    private int priceMinor;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReservationItem() { }

    public ReservationItem(UUID id, Reservation reservation, EventSeat eventSeat, int priceMinor) {
        this.id = id;
        this.reservation = reservation;
        this.eventSeat = eventSeat;
        this.priceMinor = priceMinor;
        this.createdAt = Instant.now();
    }

    public UUID getId() { return id; }
    public Reservation getReservation() { return reservation; }
    public EventSeat getEventSeat() { return eventSeat; }
    public int getPriceMinor() { return priceMinor; }
    public Instant getCreatedAt() { return createdAt; }
}
