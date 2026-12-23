package com.reserveflow.reservations;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

public interface ReservationItemRepository extends JpaRepository<ReservationItem, UUID> {
    @EntityGraph(attributePaths = {"eventSeat", "eventSeat.seat"})
    List<ReservationItem> findByReservationId(UUID reservationId);
}
