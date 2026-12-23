package com.reserveflow.events;

import com.reserveflow.seats.SeatAvailabilityState;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class EventDtos {
    private EventDtos() { }

    public record EventSummary(UUID id, String name, String slug, Instant startsAt, Instant endsAt,
                               EventStatus status, UUID venueId, String venueName) { }

    public record EventDetail(UUID id, String name, String slug, String description, Instant startsAt,
                              Instant endsAt, EventStatus status, VenueSummary venue) { }

    public record VenueSummary(UUID id, String name, String timezone, String address) { }

    public record SeatAvailability(UUID eventSeatId, UUID seatId, String section, String rowLabel,
                                   int seatNumber, Integer mapX, Integer mapY,
                                   SeatAvailabilityState state) { }

    public record SeatAvailabilityResponse(UUID eventId, List<SeatAvailability> seats) { }
}
