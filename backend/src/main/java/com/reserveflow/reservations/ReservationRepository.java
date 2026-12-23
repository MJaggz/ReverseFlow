package com.reserveflow.reservations;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {
    List<Reservation> findByUserIdOrderByCreatedAtDesc(UUID userId);

    @Query(value = """
        select id from reservations
        where status = 'HELD' and hold_expires_at <= :now
        order by hold_expires_at, id
        limit :limit
        """, nativeQuery = true)
    List<UUID> findExpiredHeldIds(@Param("now") java.time.Instant now, @Param("limit") int limit);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select reservation from Reservation reservation where reservation.id = :id")
    java.util.Optional<Reservation> findByIdForUpdate(@Param("id") UUID id);
}
