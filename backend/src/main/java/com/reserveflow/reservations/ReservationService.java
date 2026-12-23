package com.reserveflow.reservations;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reserveflow.auth.User;
import com.reserveflow.auth.UserRepository;
import com.reserveflow.events.Event;
import com.reserveflow.events.EventRepository;
import com.reserveflow.events.EventStatus;
import com.reserveflow.reservations.ReservationDtos.ReservationItemResponse;
import com.reserveflow.reservations.ReservationDtos.ReservationResponse;
import com.reserveflow.reservations.ReservationDtos.ReservationResult;
import com.reserveflow.seats.EventSeat;
import com.reserveflow.seats.EventSeatRepository;
import com.reserveflow.seats.SeatAvailabilityState;
import com.reserveflow.shared.ApiConflictException;
import com.reserveflow.shared.ApiForbiddenException;
import com.reserveflow.shared.ApiNotFoundException;
import com.reserveflow.shared.AvailabilityUpdatePublisher;
import com.reserveflow.shared.ReservationProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {
    private final UserRepository userRepository;
    private final EventRepository eventRepository;
    private final EventSeatRepository eventSeatRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;
    private final ReservationProperties reservationProperties;
    private final AvailabilityUpdatePublisher availabilityUpdatePublisher;

    public ReservationService(UserRepository userRepository, EventRepository eventRepository,
                              EventSeatRepository eventSeatRepository, ReservationRepository reservationRepository,
                              ReservationItemRepository reservationItemRepository,
                              IdempotencyRecordRepository idempotencyRecordRepository,
                              ObjectMapper objectMapper, ReservationProperties reservationProperties,
                              AvailabilityUpdatePublisher availabilityUpdatePublisher) {
        this.userRepository = userRepository;
        this.eventRepository = eventRepository;
        this.eventSeatRepository = eventSeatRepository;
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.objectMapper = objectMapper;
        this.reservationProperties = reservationProperties;
        this.availabilityUpdatePublisher = availabilityUpdatePublisher;
    }

    @Transactional
    public ReservationResult createHold(UUID userId, UUID eventId, List<UUID> requestedSeatIds,
                                        String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 255) {
            throw new IllegalArgumentException("Idempotency-Key must be present and at most 255 characters");
        }
        if (requestedSeatIds.stream().distinct().count() != requestedSeatIds.size()) {
            throw new IllegalArgumentException("eventSeatIds must not contain duplicates");
        }
        if (requestedSeatIds.isEmpty()) {
            throw new IllegalArgumentException("At least one event seat is required");
        }
        String requestHash = requestHash(eventId, requestedSeatIds);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiNotFoundException("User not found"));
        int inserted = idempotencyRecordRepository.insertIfAbsent(UUID.randomUUID(), userId, idempotencyKey,
                requestHash, IdempotencyStatus.IN_PROGRESS.name(), Instant.now().plus(24, ChronoUnit.HOURS));
        IdempotencyRecord record = idempotencyRecordRepository.findForUpdate(userId, idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Idempotency record could not be claimed"));
        if (inserted == 0) {
            if (!record.getRequestHash().equals(requestHash)) {
                throw new ApiConflictException("Idempotency-Key was already used for a different request");
            }
            if (record.getStatus() != IdempotencyStatus.COMPLETED) {
                throw new ApiConflictException("An equivalent request is already in progress");
            }
            try {
                return new ReservationResult(
                        objectMapper.readValue(record.getResponseBody(), ReservationResponse.class), true);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("Stored idempotency response could not be read", exception);
            }
        }
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ApiNotFoundException("Event not found"));
        if (event.getStatus() != EventStatus.SCHEDULED) {
            throw new ApiConflictException("Reservations are only available for scheduled events");
        }

        List<UUID> sortedSeatIds = requestedSeatIds.stream().sorted().toList();
        List<EventSeat> eventSeats = eventSeatRepository.findForUpdateByEventIdAndIdIn(eventId, sortedSeatIds);
        if (eventSeats.size() != requestedSeatIds.size()) {
            throw new ApiNotFoundException("One or more event seats were not found");
        }

        Instant now = Instant.now();
        for (EventSeat eventSeat : eventSeats) {
            if (eventSeat.getState() == SeatAvailabilityState.HELD
                    && !eventSeat.getHoldExpiresAt().isAfter(now)) {
                Reservation currentReservation = reservationRepository
                        .findByIdForUpdate(eventSeat.getCurrentReservation().getId())
                        .orElseThrow(() -> new IllegalStateException("Current reservation was not found"));
                if (currentReservation.getStatus() == ReservationStatus.HELD) {
                    currentReservation.expire(now);
                }
                eventSeat.release();
            }
            if (eventSeat.getState() != SeatAvailabilityState.AVAILABLE) {
                throw new ApiConflictException("One or more requested seats are unavailable");
            }
        }

        Instant expiresAt = now.plus(reservationProperties.getHoldDuration());
        Reservation reservation = reservationRepository.saveAndFlush(
                new Reservation(UUID.randomUUID(), user, event, ReservationStatus.HELD, expiresAt));
        List<ReservationItem> items = eventSeats.stream()
                .map(eventSeat -> {
                    eventSeat.hold(reservation, expiresAt);
                    return new ReservationItem(UUID.randomUUID(), reservation, eventSeat, eventSeat.getPriceMinor());
                })
                .toList();
        reservationItemRepository.saveAll(items);
        ReservationResponse response = toResponse(reservation, items);
        try {
            record.complete(201, objectMapper.writeValueAsString(response));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Could not store idempotency response", exception);
        }
        availabilityUpdatePublisher.publishAfterCommit(eventId, eventSeats.stream()
                .map(eventSeat -> new AvailabilityUpdatePublisher.SeatChange(
                        eventSeat.getId(), eventSeat.getState().name())).toList());
        return new ReservationResult(response, false);
    }

    @Transactional(noRollbackFor = ExpiredReservationException.class)
    public ReservationResponse confirm(UUID userId, UUID reservationId) {
        Reservation reservation = ownedReservation(userId, reservationId);
        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            return toResponse(reservation, reservationItemRepository.findByReservationId(reservationId));
        }
        if (reservation.getStatus() != ReservationStatus.HELD) {
            throw new ApiConflictException("Only an active hold can be confirmed");
        }
        List<ReservationItem> items = reservationItemRepository.findByReservationId(reservationId);
        lockInventoryRows(reservation, items);
        reservation = reservationRepository.findByIdForUpdate(reservationId).orElseThrow();
        verifyOwnership(userId, reservation);
        items = reservationItemRepository.findByReservationId(reservationId);
        if (reservation.getStatus() != ReservationStatus.HELD) {
            throw new ApiConflictException("Only an active hold can be confirmed");
        }
        Instant now = Instant.now();
        if (!reservation.getHoldExpiresAt().isAfter(now)) {
            reservation.expire(now);
            items.forEach(item -> item.getEventSeat().release());
            availabilityUpdatePublisher.publishAfterCommit(reservation.getEvent().getId(), items.stream()
                    .map(item -> new AvailabilityUpdatePublisher.SeatChange(
                            item.getEventSeat().getId(), item.getEventSeat().getState().name())).toList());
            throw new ExpiredReservationException("The reservation hold has expired");
        }
        ensureSeatState(items, reservation, SeatAvailabilityState.HELD);
        reservation.confirm("RF-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(), now);
        items.forEach(item -> item.getEventSeat().confirm());
        availabilityUpdatePublisher.publishAfterCommit(reservation.getEvent().getId(), items.stream()
                .map(item -> new AvailabilityUpdatePublisher.SeatChange(
                        item.getEventSeat().getId(), item.getEventSeat().getState().name())).toList());
        return toResponse(reservation, items);
    }

    @Transactional
    public ReservationResponse cancel(UUID userId, UUID reservationId) {
        Reservation reservation = ownedReservation(userId, reservationId);
        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            return toResponse(reservation, reservationItemRepository.findByReservationId(reservationId));
        }
        if (reservation.getStatus() == ReservationStatus.EXPIRED) {
            throw new ApiConflictException("An expired reservation cannot be cancelled");
        }
        List<ReservationItem> items = reservationItemRepository.findByReservationId(reservationId);
        lockInventoryRows(reservation, items);
        reservation = reservationRepository.findByIdForUpdate(reservationId).orElseThrow();
        verifyOwnership(userId, reservation);
        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            return toResponse(reservation, reservationItemRepository.findByReservationId(reservationId));
        }
        if (reservation.getStatus() == ReservationStatus.EXPIRED) {
            throw new ApiConflictException("An expired reservation cannot be cancelled");
        }
        items = reservationItemRepository.findByReservationId(reservationId);
        if (reservation.getStatus() != ReservationStatus.HELD
                && reservation.getStatus() != ReservationStatus.CONFIRMED) {
            throw new ApiConflictException("Only an active reservation can be cancelled");
        }
        ensureSeatState(items, reservation, null);
        reservation.cancel(Instant.now());
        items.forEach(item -> item.getEventSeat().release());
        availabilityUpdatePublisher.publishAfterCommit(reservation.getEvent().getId(), items.stream()
                .map(item -> new AvailabilityUpdatePublisher.SeatChange(
                        item.getEventSeat().getId(), item.getEventSeat().getState().name())).toList());
        return toResponse(reservation, items);
    }

    @Transactional(readOnly = true)
    public ReservationResponse get(UUID userId, UUID reservationId) {
        Reservation reservation = ownedReservation(userId, reservationId);
        return toResponse(reservation, reservationItemRepository.findByReservationId(reservationId));
    }

    @Transactional(readOnly = true)
    public List<ReservationResponse> history(UUID userId) {
        return reservationRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(reservation -> toResponse(reservation,
                        reservationItemRepository.findByReservationId(reservation.getId())))
                .toList();
    }

    private Reservation ownedReservation(UUID userId, UUID reservationId) {
        Reservation reservation = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ApiNotFoundException("Reservation not found"));
        verifyOwnership(userId, reservation);
        return reservation;
    }

    private void verifyOwnership(UUID userId, Reservation reservation) {
        if (!reservation.getUser().getId().equals(userId)) {
            throw new ApiForbiddenException("You do not own this reservation");
        }
    }

    private void lockInventoryRows(Reservation reservation, List<ReservationItem> items) {
        List<UUID> eventSeatIds = items.stream().map(item -> item.getEventSeat().getId()).sorted().toList();
        List<EventSeat> locked = eventSeatRepository.findForUpdateByEventIdAndIdIn(
                reservation.getEvent().getId(), eventSeatIds);
        if (locked.size() != eventSeatIds.size()) {
            throw new IllegalStateException("Reservation inventory is incomplete");
        }
    }

    private void ensureSeatState(List<ReservationItem> items, Reservation reservation,
                                 SeatAvailabilityState expectedState) {
        boolean valid = items.stream().allMatch(item -> {
            EventSeat eventSeat = item.getEventSeat();
            boolean ownerMatches = eventSeat.getCurrentReservation() != null
                    && eventSeat.getCurrentReservation().getId().equals(reservation.getId());
            return ownerMatches && (expectedState == null || eventSeat.getState() == expectedState);
        });
        if (!valid) {
            throw new ApiConflictException("Reservation inventory is no longer in a valid state");
        }
    }

    private ReservationResponse toResponse(Reservation reservation, List<ReservationItem> items) {
        List<ReservationItemResponse> itemResponses = items.stream()
                .map(item -> {
                    var seat = item.getEventSeat().getSeat();
                    return new ReservationItemResponse(item.getEventSeat().getId(), seat.getId(),
                            seat.getSection(), seat.getRowLabel(), seat.getSeatNumber(), item.getPriceMinor());
                })
                .toList();
        return new ReservationResponse(reservation.getId(), reservation.getEvent().getId(), reservation.getStatus(),
                reservation.getHoldExpiresAt(), reservation.getConfirmedAt(), reservation.getCancelledAt(),
                reservation.getConfirmationReference(), itemResponses, reservation.getCreatedAt());
    }

    private String requestHash(UUID eventId, List<UUID> seatIds) {
        String payload = eventId + ":" + seatIds.stream().sorted(Comparator.naturalOrder())
                .map(UUID::toString).collect(Collectors.joining(","));
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not hash idempotency request", exception);
        }
    }
}
