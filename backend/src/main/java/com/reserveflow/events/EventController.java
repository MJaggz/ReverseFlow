package com.reserveflow.events;

import com.reserveflow.events.EventDtos.EventDetail;
import com.reserveflow.events.EventDtos.EventSummary;
import com.reserveflow.events.EventDtos.SeatAvailabilityResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/events")
public class EventController {
    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    Page<EventSummary> list(@RequestParam(defaultValue = "0") @Min(0) int page,
                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return eventService.findEvents(page, size);
    }

    @GetMapping("/{eventId}")
    EventDetail get(@PathVariable UUID eventId) {
        return eventService.getEvent(eventId);
    }

    @GetMapping("/{eventId}/seats")
    SeatAvailabilityResponse seats(@PathVariable UUID eventId) {
        return eventService.getAvailability(eventId);
    }
}
