package com.reserveflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.reserveflow.auth.User;
import com.reserveflow.auth.UserRepository;
import com.reserveflow.auth.UserRole;
import com.reserveflow.events.EventRepository;
import com.reserveflow.events.EventStatus;
import com.reserveflow.reservations.Reservation;
import com.reserveflow.reservations.ReservationDtos.ReservationResult;
import com.reserveflow.reservations.ReservationService;
import com.reserveflow.reservations.ReservationStatus;
import com.reserveflow.seats.EventSeat;
import com.reserveflow.seats.EventSeatRepository;
import com.reserveflow.seats.SeatAvailabilityState;
import com.reserveflow.shared.ApiConflictException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers
class ReservationConcurrencyIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureDatasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
    }

    @Autowired private ReservationService reservationService;
    @Autowired private UserRepository userRepository;
    @Autowired private EventRepository eventRepository;
    @Autowired private EventSeatRepository eventSeatRepository;
    private final List<ExecutorService> executors = new ArrayList<>();

    @AfterEach
    void shutDownExecutors() {
        executors.forEach(ExecutorService::shutdownNow);
    }

    @Test
    void simultaneousDifferentUsersProduceExactlyOneSuccessfulHold() throws Exception {
        UUID eventId = scheduledEventId();
        UUID eventSeatId = availableSeat(eventId).getId();
        List<User> users = createUsers(8);
        ExecutorService executor = executor(8);
        CountDownLatch ready = new CountDownLatch(users.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ReservationResult>> futures = new ArrayList<>();

        for (User user : users) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                start.await(10, TimeUnit.SECONDS);
                return reservationService.createHold(user.getId(), eventId, List.of(eventSeatId),
                        UUID.randomUUID().toString());
            }));
        }
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        int successes = 0;
        int conflicts = 0;
        for (Future<ReservationResult> future : futures) {
            try {
                future.get(20, TimeUnit.SECONDS);
                successes++;
            } catch (java.util.concurrent.ExecutionException exception) {
                if (exception.getCause() instanceof ApiConflictException) {
                    conflicts++;
                } else {
                    throw exception;
                }
            }
        }

        assertThat(successes).isEqualTo(1);
        assertThat(conflicts).isEqualTo(users.size() - 1);
    }

    @Test
    void concurrentRetriesWithOneIdempotencyKeyReplayOneReservation() throws Exception {
        UUID eventId = scheduledEventId();
        UUID eventSeatId = availableSeat(eventId).getId();
        User user = createUsers(1).getFirst();
        String key = UUID.randomUUID().toString();
        ExecutorService executor = executor(5);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ReservationResult>> futures = new ArrayList<>();

        for (int index = 0; index < 5; index++) {
            futures.add(executor.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return reservationService.createHold(user.getId(), eventId, List.of(eventSeatId), key);
            }));
        }
        start.countDown();

        List<ReservationResult> results = futures.stream().map(future -> get(future)).toList();
        assertThat(results).allMatch(result -> result.reservation().id().equals(results.getFirst().reservation().id()));
        assertThat(results).extracting(ReservationResult::replayed)
                .containsExactlyInAnyOrder(false, true, true, true, true);
    }

    @Test
    void simultaneousCancellationIsIdempotentAndReleasesTheSeat() throws Exception {
        UUID eventId = scheduledEventId();
        UUID eventSeatId = availableSeat(eventId).getId();
        User user = createUsers(1).getFirst();
        ReservationResult hold = reservationService.createHold(user.getId(), eventId, List.of(eventSeatId),
                UUID.randomUUID().toString());
        ExecutorService executor = executor(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<ReservationStatus> first = executor.submit(() -> {
            start.await(10, TimeUnit.SECONDS);
            return reservationService.cancel(user.getId(), hold.reservation().id()).status();
        });
        Future<ReservationStatus> second = executor.submit(() -> {
            start.await(10, TimeUnit.SECONDS);
            return reservationService.cancel(user.getId(), hold.reservation().id()).status();
        });
        start.countDown();

        assertThat(first.get(20, TimeUnit.SECONDS)).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(second.get(20, TimeUnit.SECONDS)).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(eventSeatRepository.findById(eventSeatId).orElseThrow().getState())
                .isEqualTo(SeatAvailabilityState.AVAILABLE);
    }

    @Test
    void confirmationAfterCancellationIsRejected() {
        UUID eventId = scheduledEventId();
        UUID eventSeatId = availableSeat(eventId).getId();
        User user = createUsers(1).getFirst();
        ReservationResult hold = reservationService.createHold(user.getId(), eventId, List.of(eventSeatId),
                UUID.randomUUID().toString());

        reservationService.cancel(user.getId(), hold.reservation().id());

        assertThatThrownBy(() -> reservationService.confirm(user.getId(), hold.reservation().id()))
                .isInstanceOf(ApiConflictException.class)
                .hasMessageContaining("Only an active hold");
    }

    private UUID scheduledEventId() {
        return eventRepository.findByStatusOrderByStartsAt(EventStatus.SCHEDULED).getFirst().getId();
    }

    private EventSeat availableSeat(UUID eventId) {
        return eventSeatRepository.findByEventIdOrderById(eventId).stream()
                .filter(seat -> seat.getState() == SeatAvailabilityState.AVAILABLE)
                .findFirst()
                .orElseThrow();
    }

    private List<User> createUsers(int count) {
        List<User> users = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            users.add(userRepository.save(new User(UUID.randomUUID(),
                    "concurrency-" + UUID.randomUUID() + "@example.com", "hash", UserRole.USER)));
        }
        return userRepository.saveAllAndFlush(users);
    }

    private ExecutorService executor(int size) {
        ExecutorService executor = Executors.newFixedThreadPool(size);
        executors.add(executor);
        return executor;
    }

    private ReservationResult get(Future<ReservationResult> future) {
        try {
            return future.get(20, TimeUnit.SECONDS);
        } catch (Exception exception) {
            throw new AssertionError(exception);
        }
    }
}
