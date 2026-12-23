package com.reserveflow.shared;

import com.reserveflow.auth.ReserveFlowPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private final StringRedisTemplate redis;
    private final RateLimitProperties properties;

    public RateLimitFilter(StringRedisTemplate redis, RateLimitProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!isHoldRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        String key = "rate-limit:hold:" + requesterKey(request);
        try {
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, WINDOW);
            }
            if (count != null && count > properties.getHoldRequestsPerMinute()) {
                response.setStatus(429);
                response.setHeader("Retry-After", "60");
                response.setContentType("application/json");
                response.getWriter().write("{\"status\":429,\"code\":\"RATE_LIMITED\","
                        + "\"message\":\"Too many hold requests\"}");
                return;
            }
        } catch (RuntimeException exception) {
            // Rate limiting is protective, not part of reservation correctness. Fail open when Redis is down.
            log.warn("Redis rate limiting unavailable; allowing request", exception);
        }
        filterChain.doFilter(request, response);
    }

    private boolean isHoldRequest(HttpServletRequest request) {
        return "POST".equalsIgnoreCase(request.getMethod())
                && request.getRequestURI().matches("/api/v1/events/[^/]+/holds");
    }

    private String requesterKey(HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof ReserveFlowPrincipal principal) {
            return "user:" + principal.userId();
        }
        return "ip:" + request.getRemoteAddr();
    }
}
