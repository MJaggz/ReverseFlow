package com.reserveflow.reservations;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, UUID> {
    Optional<IdempotencyRecord> findByUserIdAndIdempotencyKey(UUID userId, String idempotencyKey);

    @Modifying
    @Query(value = """
        INSERT INTO idempotency_records
            (id, user_id, idempotency_key, request_hash, status, created_at, expires_at)
        VALUES (:id, :userId, :key, :requestHash, :status, CURRENT_TIMESTAMP, :expiresAt)
        ON CONFLICT (user_id, idempotency_key) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") UUID userId,
                       @Param("key") String key, @Param("requestHash") String requestHash,
                       @Param("status") String status, @Param("expiresAt") java.time.Instant expiresAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select record from IdempotencyRecord record
        where record.user.id = :userId and record.idempotencyKey = :key
        """)
    Optional<IdempotencyRecord> findForUpdate(@Param("userId") UUID userId, @Param("key") String key);
}
