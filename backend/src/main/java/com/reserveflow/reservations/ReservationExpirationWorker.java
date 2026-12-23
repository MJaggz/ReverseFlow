package com.reserveflow.reservations;

import com.reserveflow.seats.EventSeat;
import com.reserveflow.seats.EventSeatRepository;
import com.reserveflow.seats.SeatAvailabilityState;
import com.reserveflow.shared.AvailabilityUpdatePublisher;
import com.reserveflow.shared.ReservationProperties;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ReservationExpirationWorker {
    private static final Logger log = LoggerFactory.getLogger(ReservationExpirationWorker.class);
    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final EventSeatRepository eventSeatRepository;
    private final ReservationProperties properties;
    private final AvailabilityUpdatePublisher availabilityUpdatePublisher;

    public ReservationExpirationWorker(ReservationRepository reservationRepository,
                                       ReservationItemRepository reservationItemRepository,
                                       EventSeatRepository eventSeatRepository,
                                       ReservationProperties properties,
                                       AvailabilityUpdatePublisher availabilityUpdatePublisher) {
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.eventSeatRepository = eventSeatRepository;
        this.properties = properties;
        this.availabilityUpdatePublisher = availabilityUpdatePublisher;
    }

    @Scheduled(fixedDelayString = "${reserveflow.reservation.expiration-worker-delay:PT10S}")
    @Transactional
    public void releaseExpiredReservations() {
        expireBatch(Instant.now());
    }

    @Transactional
    public int expireBatch(Instant now) {
        int expired = 0;
        List<UUID> candidates = reservationRepository.findExpiredHeldIds(
                now, properties.getExpirationBatchSize());
        for (UUID reservationId : candidates) {
            Reservation reservation = reservationRepository.findById(reservationId).orElse(null);
            if (reservation == null || reservation.getStatus() != ReservationStatus.HELD
                    || reservation.getHoldExpiresAt().isAfter(now)) {
                continue;
            }
            List<ReservationItem> items = reservationItemRepository.findByReservationId(reservationId);
            List<UUID> eventSeatIds = items.stream().map(item -> item.getEventSeat().getId()).sorted().toList();
            List<EventSeat> lockedSeats = eventSeatRepository.findForUpdateByEventIdAndIdIn(
                    reservation.getEvent().getId(), eventSeatIds);
            if (lockedSeats.size() != eventSeatIds.size()) {
                log.warn("Skipping expired reservation {} because inventory is incomplete", reservationId);
                continue;
            }
            reservation = reservationRepository.findByIdForUpdate(reservationId).orElse(null);
            if (reservation == null || reservation.getStatus() != ReservationStatus.HELD
                    || reservation.getHoldExpiresAt().isAfter(now)) {
                continue;
            }
            items = reservationItemRepository.findByReservationId(reservationId);
            boolean ownedHeldSeats = items.stream().allMatch(item -> {
                EventSeat eventSeat = item.getEventSeat();
                return eventSeat.getState() == SeatAvailabilityState.HELD
                        && eventSeat.getCurrentReservation() != null
                        && eventSeat.getCurrentReservation().getId().equals(reservationId);
            });
            if (!ownedHeldSeats) {
                log.warn("Skipping expired reservation {} because inventory state changed", reservationId);
                continue;
            }
            reservation.expire(now);
            items.forEach(item -> item.getEventSeat().release());
            availabilityUpdatePublisher.publishAfterCommit(reservation.getEvent().getId(), items.stream()
                    .map(item -> new AvailabilityUpdatePublisher.SeatChange(
                            item.getEventSeat().getId(), item.getEventSeat().getState().name())).toList());
            expired++;
        }
        return expired;
    }
}
