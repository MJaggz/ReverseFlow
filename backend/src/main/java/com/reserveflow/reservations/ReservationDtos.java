package com.reserveflow.reservations;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ReservationDtos {
    private ReservationDtos() { }

    public record CreateReservationRequest(
            @NotEmpty @Size(max = 10) List<UUID> eventSeatIds) { }

    public record ReservationItemResponse(UUID eventSeatId, UUID seatId, String section,
                                          String rowLabel, int seatNumber, int priceMinor) { }

    public record ReservationResponse(UUID id, UUID eventId, ReservationStatus status,
                                      Instant holdExpiresAt, Instant confirmedAt, Instant cancelledAt,
                                      String confirmationReference, List<ReservationItemResponse> items,
                                      Instant createdAt) { }

    public record ReservationResult(ReservationResponse reservation, boolean replayed) { }
}
