package com.ashokjung.oms.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.json.JsonMapper;

class RateLimitFilterTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class, Mockito.RETURNS_DEEP_STUBS);
    private final RateLimitFilter filter = new RateLimitFilter(redis, new Problems(JsonMapper.builder().build()), 2);

    private int statusAfterCall() throws Exception {
        org.springframework.mock.web.MockHttpServletRequest request = new org.springframework.mock.web.MockHttpServletRequest("GET", "/api/v1/orders");
        org.springframework.mock.web.MockHttpServletResponse response = new org.springframework.mock.web.MockHttpServletResponse();
        filter.doFilter(request, response, new org.springframework.mock.web.MockFilterChain());
        return response.getStatus();
    }

    @Test
    void refusesRequestsAboveTheLimit() throws Exception {
        when(redis.opsForValue().increment(anyString())).thenReturn(1L, 2L, 3L);
        assertThat(statusAfterCall()).isEqualTo(200);
        assertThat(statusAfterCall()).isEqualTo(200);
        assertThat(statusAfterCall()).isEqualTo(429);
    }

    @Test
    void allowsRequestsWhenRedisIsDown() throws Exception {
        when(redis.opsForValue().increment(anyString())).thenThrow(new IllegalStateException("down"));
        assertThat(statusAfterCall()).isEqualTo(200);
    }
}
