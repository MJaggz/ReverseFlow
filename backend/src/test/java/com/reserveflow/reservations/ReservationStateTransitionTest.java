package com.reserveflow.reservations;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.reserveflow.auth.User;
import com.reserveflow.auth.UserRole;
import com.reserveflow.events.Event;
import com.reserveflow.events.EventStatus;
import com.reserveflow.events.Venue;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ReservationStateTransitionTest {
    private final Venue venue = new Venue(UUID.randomUUID(), "Test venue", "UTC", null);
    private final Event event = new Event(UUID.randomUUID(), venue, "Test event", "test-event", null,
            Instant.now().plus(1, ChronoUnit.DAYS), Instant.now().plus(26, ChronoUnit.HOURS),
            EventStatus.SCHEDULED);
    private final User user = new User(UUID.randomUUID(), "test@example.com", "hash", UserRole.USER);

    @Test
    void heldReservationCanConfirmOnlyOnce() {
        Reservation reservation = held();
        reservation.confirm("RF-TEST", Instant.now());

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        assertThatThrownBy(() -> reservation.confirm("RF-AGAIN", Instant.now()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void heldReservationCanCancelAndCannotExpireAfterCancellation() {
        Reservation reservation = held();
        reservation.cancel(Instant.now());

        assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELLED);
        assertThatThrownBy(() -> reservation.expire(Instant.now()))
                .isInstanceOf(IllegalStateException.class);
    }

    private Reservation held() {
        return new Reservation(UUID.randomUUID(), user, event, ReservationStatus.HELD,
                Instant.now().plus(5, ChronoUnit.MINUTES));
    }
}
