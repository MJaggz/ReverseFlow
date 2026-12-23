package com.reserveflow.shared;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
public class AvailabilityUpdatePublisher {
    private static final Logger log = LoggerFactory.getLogger(AvailabilityUpdatePublisher.class);
    private final CacheManager cacheManager;
    private final SimpMessagingTemplate messagingTemplate;

    public AvailabilityUpdatePublisher(ObjectProvider<CacheManager> cacheManager,
                                       SimpMessagingTemplate messagingTemplate) {
        this.cacheManager = cacheManager.getIfAvailable();
        this.messagingTemplate = messagingTemplate;
    }

    public void publishAfterCommit(UUID eventId, List<SeatChange> changes) {
        Runnable action = () -> publishNow(eventId, changes);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { action.run(); }
            });
        } else {
            action.run();
        }
    }

    public void publishNow(UUID eventId, List<SeatChange> changes) {
        try {
            Cache cache = cacheManager == null ? null : cacheManager.getCache(CacheNames.SEAT_AVAILABILITY);
            if (cache != null) {
                cache.evict(eventId);
            }
        } catch (RuntimeException exception) {
            log.warn("Could not invalidate seat availability cache for event {}", eventId, exception);
        }
        try {
            messagingTemplate.convertAndSend("/topic/events/" + eventId + "/availability",
                    new AvailabilityUpdate(eventId, changes, Instant.now()));
        } catch (RuntimeException exception) {
            log.warn("Could not publish availability update for event {}", eventId, exception);
        }
    }

    public record SeatChange(UUID eventSeatId, String state) { }
    public record AvailabilityUpdate(UUID eventId, List<SeatChange> changes, Instant occurredAt) { }
}
