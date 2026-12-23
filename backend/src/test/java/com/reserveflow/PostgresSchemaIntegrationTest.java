package com.reserveflow;

import static org.assertj.core.api.Assertions.assertThat;

import com.reserveflow.auth.User;
import com.reserveflow.auth.UserRepository;
import com.reserveflow.auth.UserRole;
import com.reserveflow.events.EventRepository;
import com.reserveflow.events.EventStatus;
import com.reserveflow.reservations.Reservation;
import com.reserveflow.reservations.IdempotencyRecord;
import com.reserveflow.reservations.IdempotencyRecordRepository;
import com.reserveflow.reservations.IdempotencyStatus;
import com.reserveflow.reservations.ReservationRepository;
import com.reserveflow.reservations.ReservationStatus;
import com.reserveflow.seats.EventSeatRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@DataJpaTest
@Testcontainers
class PostgresSchemaIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
    }

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private EventSeatRepository eventSeatRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Test
    void migrationsCreateRealisticSeedData() {
        assertThat(eventRepository.count()).isEqualTo(3);
        assertThat(eventRepository.findByStatusOrderByStartsAt(EventStatus.SCHEDULED)).hasSize(3);
        assertThat(eventSeatRepository.count()).isEqualTo(60);
    }

    @Test
    void eventSeatLockQueryReturnsRequestedRowsInDeterministicOrder() {
        UUID eventId = eventRepository.findByStatusOrderByStartsAt(EventStatus.SCHEDULED).getFirst().getId();
        List<UUID> requestedIds = eventSeatRepository.findByEventIdOrderById(eventId)
                .stream()
                .limit(2)
                .map(eventSeat -> eventSeat.getId())
                .toList();

        var lockedSeats = eventSeatRepository.findForUpdateByEventIdAndIdIn(eventId, requestedIds);

        assertThat(lockedSeats).hasSize(2);
        assertThat(lockedSeats).extracting(eventSeat -> eventSeat.getId())
                .isSortedAccordingTo(UUID::compareTo);
    }

    @Test
    void reservationLifecycleStatusesPersistThroughJpa() {
        User user = userRepository.saveAndFlush(new User(
                UUID.randomUUID(),
                "schema-test@example.com",
                "not-a-real-password-hash",
                UserRole.USER));
        var event = eventRepository.findByStatusOrderByStartsAt(EventStatus.SCHEDULED).getFirst();
        Instant expiry = Instant.now().plus(5, ChronoUnit.MINUTES);
        Reservation reservation = reservationRepository.saveAndFlush(
                new Reservation(UUID.randomUUID(), user, event, ReservationStatus.HELD, expiry));

        assertThat(reservationRepository.findById(reservation.getId()).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.HELD);

        reservation.expire(Instant.now());
        reservationRepository.saveAndFlush(reservation);

        assertThat(reservationRepository.findById(reservation.getId()).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.EXPIRED);
    }

    @Test
    void idempotencyRecordIsScopedToUserAndKey() {
        User user = userRepository.saveAndFlush(new User(
                UUID.randomUUID(),
                "idempotency-test@example.com",
                "not-a-real-password-hash",
                UserRole.USER));
        String key = "hold-request-123";

        idempotencyRecordRepository.saveAndFlush(new IdempotencyRecord(
                UUID.randomUUID(),
                user,
                key,
                "request-sha256",
                IdempotencyStatus.COMPLETED,
                Instant.now().plus(1, ChronoUnit.HOURS)));

        var found = idempotencyRecordRepository.findByUserIdAndIdempotencyKey(user.getId(), key);

        assertThat(found).isPresent();
        assertThat(found.orElseThrow().getStatus()).isEqualTo(IdempotencyStatus.COMPLETED);
    }
}
