package com.reserveflow.events;

import com.reserveflow.events.EventDtos.EventDetail;
import com.reserveflow.events.EventDtos.EventSummary;
import com.reserveflow.events.EventDtos.SeatAvailability;
import com.reserveflow.events.EventDtos.SeatAvailabilityResponse;
import com.reserveflow.events.EventDtos.VenueSummary;
import com.reserveflow.seats.EventSeat;
import com.reserveflow.seats.EventSeatRepository;
import com.reserveflow.seats.SeatAvailabilityState;
import com.reserveflow.shared.ApiNotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventService {
    private final EventRepository eventRepository;
    private final EventSeatRepository eventSeatRepository;

    public EventService(EventRepository eventRepository, EventSeatRepository eventSeatRepository) {
        this.eventRepository = eventRepository;
        this.eventSeatRepository = eventSeatRepository;
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = com.reserveflow.shared.CacheNames.EVENTS,
            key = "'page:' + #page + ':size:' + #size")
    public Page<EventSummary> findEvents(int page, int size) {
        PageRequest request = PageRequest.of(page, Math.min(size, 100), Sort.by("startsAt").ascending());
        return eventRepository.findAll(request).map(event -> new EventSummary(
                event.getId(), event.getName(), event.getSlug(), event.getStartsAt(), event.getEndsAt(),
                event.getStatus(), event.getVenue().getId(), event.getVenue().getName()));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = com.reserveflow.shared.CacheNames.EVENT_DETAILS, key = "#eventId")
    public EventDetail getEvent(UUID eventId) {
        Event event = eventRepository.findById(eventId)
                .orElseThrow(() -> new ApiNotFoundException("Event not found"));
        Venue venue = event.getVenue();
        return new EventDetail(event.getId(), event.getName(), event.getSlug(), event.getDescription(),
                event.getStartsAt(), event.getEndsAt(), event.getStatus(),
                new VenueSummary(venue.getId(), venue.getName(), venue.getTimezone(), venue.getAddress()));
    }

    @Transactional(readOnly = true)
    @Cacheable(cacheNames = com.reserveflow.shared.CacheNames.SEAT_AVAILABILITY, key = "#eventId")
    public SeatAvailabilityResponse getAvailability(UUID eventId) {
        if (!eventRepository.existsById(eventId)) {
            throw new ApiNotFoundException("Event not found");
        }
        Instant now = Instant.now();
        List<SeatAvailability> seats = eventSeatRepository.findByEventIdOrderById(eventId).stream()
                .map(eventSeat -> toSeatAvailability(eventSeat, now))
                .toList();
        return new SeatAvailabilityResponse(eventId, seats);
    }

    private SeatAvailability toSeatAvailability(EventSeat eventSeat, Instant now) {
        SeatAvailabilityState state = eventSeat.getState();
        if (state == SeatAvailabilityState.HELD && eventSeat.getHoldExpiresAt().isBefore(now)) {
            state = SeatAvailabilityState.AVAILABLE;
        }
        var seat = eventSeat.getSeat();
        return new SeatAvailability(eventSeat.getId(), seat.getId(), seat.getSection(), seat.getRowLabel(),
                seat.getSeatNumber(), seat.getMapX(), seat.getMapY(), state);
    }
}
