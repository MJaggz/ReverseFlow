package com.reserveflow.shared;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "reserveflow.rate-limit")
public class RateLimitProperties {
    private int holdRequestsPerMinute = 30;

    public int getHoldRequestsPerMinute() { return holdRequestsPerMinute; }
    public void setHoldRequestsPerMinute(int holdRequestsPerMinute) { this.holdRequestsPerMinute = holdRequestsPerMinute; }
}
