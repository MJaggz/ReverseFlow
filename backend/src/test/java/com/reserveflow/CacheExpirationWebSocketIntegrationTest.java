package com.reserveflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

import com.reserveflow.auth.User;
import com.reserveflow.auth.UserRepository;
import com.reserveflow.auth.UserRole;
import com.reserveflow.events.EventRepository;
import com.reserveflow.events.EventStatus;
import com.reserveflow.events.EventService;
import com.reserveflow.reservations.ReservationRepository;
import com.reserveflow.reservations.ReservationService;
import com.reserveflow.reservations.ReservationStatus;
import com.reserveflow.reservations.ReservationExpirationWorker;
import com.reserveflow.reservations.ReservationDtos.ReservationResult;
import com.reserveflow.seats.EventSeatRepository;
import com.reserveflow.seats.SeatAvailabilityState;
import com.reserveflow.shared.AvailabilityUpdatePublisher;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CacheExpirationWebSocketIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7-alpine")
            .withExposedPorts(6379);

    @DynamicPropertySource
    static void configureServices(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.data.redis.host", REDIS::getHost);
        registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
        registry.add("spring.flyway.enabled", () -> true);
    }

    @Autowired private EventService eventService;
    @Autowired private ReservationService reservationService;
    @Autowired private ReservationExpirationWorker expirationWorker;
    @Autowired private UserRepository userRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private EventSeatRepository eventSeatRepository;
    @Autowired private ReservationRepository reservationRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockBean private org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;

    @Test
    void successfulHoldInvalidatesSeatAvailabilityCacheAndPublishesUpdate() {
        UUID eventId = scheduledEventId();
        UUID eventSeatId = availableSeat(eventId);
        User user = newUser();

        assertThat(eventService.getAvailability(eventId).seats()).anyMatch(seat ->
                seat.eventSeatId().equals(eventSeatId) && seat.state() == SeatAvailabilityState.AVAILABLE);

        ReservationResult result = reservationService.createHold(user.getId(), eventId, List.of(eventSeatId),
                UUID.randomUUID().toString());

        assertThat(eventService.getAvailability(eventId).seats()).anyMatch(seat ->
                seat.eventSeatId().equals(eventSeatId) && seat.state() == SeatAvailabilityState.HELD);
        verify(messagingTemplate).convertAndSend(
                org.mockito.ArgumentMatchers.contains("/topic/events/" + eventId + "/availability"),
                org.mockito.ArgumentMatchers.any(AvailabilityUpdatePublisher.AvailabilityUpdate.class));
        reservationService.cancel(user.getId(), result.reservation().id());
    }

    @Test
    void expirationWorkerReleasesExpiredHoldAndPublishesAvailabilityUpdate() {
        UUID eventId = scheduledEventId();
        UUID eventSeatId = availableSeat(eventId);
        User user = newUser();
        ReservationResult result = reservationService.createHold(user.getId(), eventId, List.of(eventSeatId),
                UUID.randomUUID().toString());
        jdbcTemplate.update("update reservations set hold_expires_at = ? where id = ?",
                Instant.now().minusSeconds(1), result.reservation().id());

        int expired = expirationWorker.expireBatch(Instant.now());

        assertThat(expired).isEqualTo(1);
        assertThat(reservationRepository.findById(result.reservation().id()).orElseThrow().getStatus())
                .isEqualTo(ReservationStatus.EXPIRED);
        assertThat(eventSeatRepository.findById(eventSeatId).orElseThrow().getState())
                .isEqualTo(SeatAvailabilityState.AVAILABLE);
    }

    private UUID scheduledEventId() {
        return eventRepository.findByStatusOrderByStartsAt(EventStatus.SCHEDULED).getFirst().getId();
    }

    private UUID availableSeat(UUID eventId) {
        return eventSeatRepository.findByEventIdOrderById(eventId).stream()
                .filter(seat -> seat.getState() == SeatAvailabilityState.AVAILABLE)
                .findFirst().orElseThrow().getId();
    }

    private User newUser() {
        return userRepository.saveAndFlush(new User(UUID.randomUUID(),
                "cache-test-" + UUID.randomUUID() + "@example.com", "hash", UserRole.USER));
    }
}
