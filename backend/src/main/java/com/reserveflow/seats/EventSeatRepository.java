package com.reserveflow.seats;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EventSeatRepository extends JpaRepository<EventSeat, UUID> {
    @EntityGraph(attributePaths = {"seat"})
    List<EventSeat> findByEventIdOrderById(UUID eventId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select eventSeat
        from EventSeat eventSeat
        where eventSeat.event.id = :eventId
          and eventSeat.id in :eventSeatIds
        order by eventSeat.id
        """)
    List<EventSeat> findForUpdateByEventIdAndIdIn(
            @Param("eventId") UUID eventId,
            @Param("eventSeatIds") List<UUID> eventSeatIds);
}
