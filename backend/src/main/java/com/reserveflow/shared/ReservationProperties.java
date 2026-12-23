package com.reserveflow.shared;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "reserveflow.reservation")
public class ReservationProperties {
    private Duration holdDuration = Duration.ofMinutes(5);
    private Duration expirationWorkerDelay = Duration.ofSeconds(10);
    private int expirationBatchSize = 100;

    public Duration getHoldDuration() { return holdDuration; }
    public void setHoldDuration(Duration holdDuration) { this.holdDuration = holdDuration; }
    public Duration getExpirationWorkerDelay() { return expirationWorkerDelay; }
    public void setExpirationWorkerDelay(Duration expirationWorkerDelay) { this.expirationWorkerDelay = expirationWorkerDelay; }
    public int getExpirationBatchSize() { return expirationBatchSize; }
    public void setExpirationBatchSize(int expirationBatchSize) { this.expirationBatchSize = expirationBatchSize; }
}
