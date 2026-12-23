package com.ashokjung.oms.platform.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fixed one-minute window per user (or per address before login), shared by all instances through Redis. When Redis is down
 * requests are allowed: losing the limit for a while is better than losing all orders.
 */
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Logger LOG = LoggerFactory.getLogger(RateLimitFilter.class);

    private final StringRedisTemplate redis;
    private final Problems problems;
    private final int limitPerMinute;

    public RateLimitFilter(StringRedisTemplate redis, Problems problems, int limitPerMinute) {
        this.redis = redis;
        this.problems = problems;
        this.limitPerMinute = limitPerMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String who = authentication != null ? "user:" + authentication.getName() : "ip:" + request.getRemoteAddr();
        if (count(who) > limitPerMinute) {
            response.setHeader(HttpHeaders.RETRY_AFTER, "60");
            problems.write(response, HttpStatus.TOO_MANY_REQUESTS, "rate-limited", "Too many requests; wait a minute");
            return;
        }
        chain.doFilter(request, response);
    }

    private long count(String who) {
        try {
            String key = "rate:" + who + ":" + System.currentTimeMillis() / 60_000;
            Long count = redis.opsForValue().increment(key);
            if (count != null && count == 1) {
                redis.expire(key, Duration.ofMinutes(2));
            }
            return count == null ? 0 : count;
        } catch (RuntimeException e) {
            LOG.warn("Rate limit skipped, Redis is not available: {}", e.toString());
            return 0;
        }
    }
}
