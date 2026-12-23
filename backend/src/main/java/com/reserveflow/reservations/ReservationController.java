package com.reserveflow.reservations;

import com.reserveflow.auth.ReserveFlowPrincipal;
import com.reserveflow.reservations.ReservationDtos.CreateReservationRequest;
import com.reserveflow.reservations.ReservationDtos.ReservationResponse;
import com.reserveflow.reservations.ReservationDtos.ReservationResult;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ReservationController {
    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/events/{eventId}/holds")
    ResponseEntity<ReservationResponse> createHold(
            @AuthenticationPrincipal ReserveFlowPrincipal principal,
            @PathVariable UUID eventId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateReservationRequest request) {
        ReservationResult result = reservationService.createHold(
                principal.userId(), eventId, request.eventSeatIds(), idempotencyKey);
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(result.reservation());
    }

    @GetMapping("/holds/{reservationId}")
    ReservationResponse getHold(@AuthenticationPrincipal ReserveFlowPrincipal principal,
                                @PathVariable UUID reservationId) {
        return reservationService.get(principal.userId(), reservationId);
    }

    @PostMapping("/holds/{reservationId}/confirm")
    ReservationResponse confirm(@AuthenticationPrincipal ReserveFlowPrincipal principal,
                                @PathVariable UUID reservationId) {
        return reservationService.confirm(principal.userId(), reservationId);
    }

    @DeleteMapping("/holds/{reservationId}")
    ReservationResponse release(@AuthenticationPrincipal ReserveFlowPrincipal principal,
                                @PathVariable UUID reservationId) {
        return reservationService.cancel(principal.userId(), reservationId);
    }

    @GetMapping("/reservations")
    List<ReservationResponse> history(@AuthenticationPrincipal ReserveFlowPrincipal principal) {
        return reservationService.history(principal.userId());
    }

    @GetMapping("/reservations/{reservationId}")
    ReservationResponse getReservation(@AuthenticationPrincipal ReserveFlowPrincipal principal,
                                       @PathVariable UUID reservationId) {
        return reservationService.get(principal.userId(), reservationId);
    }

    @PostMapping("/reservations/{reservationId}/cancel")
    ReservationResponse cancel(@AuthenticationPrincipal ReserveFlowPrincipal principal,
                               @PathVariable UUID reservationId) {
        return reservationService.cancel(principal.userId(), reservationId);
    }
}
