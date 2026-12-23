package com.ashokjung.oms.platform.web;

import com.ashokjung.oms.platform.config.OmsProperties;
import com.ashokjung.oms.shared.application.Role;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfiguration {

    /** Everybody is this user when login is switched off. */
    static final String LOCAL_USER = "local-user";
    private static final Logger LOG = LoggerFactory.getLogger(SecurityConfiguration.class);

    private static final String[] PUBLIC = {
        "/actuator/health/**", "/actuator/prometheus", "/v3/api-docs/**", "/v3/api-docs.yaml", "/swagger-ui/**", "/swagger-ui.html"};

    @Bean
    SecurityFilterChain api(HttpSecurity http, Problems problems, StringRedisTemplate redis, OmsProperties properties,
                            CorsConfigurationSource corsConfigurationSource) throws Exception {
        boolean login = properties.authEnabled();
        AuthenticationEntryPoint unauthenticated = (request, response, e) -> {
            if (login) {
                response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                problems.write(response, HttpStatus.UNAUTHORIZED, "unauthenticated", "A valid bearer token is needed");
            } else {
                // Without login the whole API is open, so only an address outside of it can end up here.
                problems.write(response, HttpStatus.NOT_FOUND, "not-found", "Nothing at this address; see /swagger-ui.html");
            }
        };
        http
                // Stateless API with bearer tokens: browsers never attach credentials by themselves, so CSRF does not apply.
                .csrf(csrf -> csrf.disable()) // nosemgrep: java.spring.security.audit.spring-csrf-disabled.spring-csrf-disabled
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(headers -> headers.contentSecurityPolicy(csp -> csp.policyDirectives(
                        "default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; frame-ancestors 'none'")))
                .authorizeHttpRequests(requests -> {
                    requests.requestMatchers(PUBLIC).permitAll();
                    requests.requestMatchers(HomeConfiguration.PATHS).permitAll();
                    if (login) {
                        requests.requestMatchers("/api/v1/**").authenticated();
                    } else {
                        requests.requestMatchers("/api/v1/**").permitAll();
                    }
                    requests.anyRequest().denyAll();
                })
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(unauthenticated)
                        .accessDeniedHandler((request, response, e) ->
                                problems.write(response, HttpStatus.FORBIDDEN, "forbidden", "Access denied")))
                .addFilterAfter(new RateLimitFilter(redis, problems, properties.rateLimitPerMinute()),
                        BearerTokenAuthenticationFilter.class);
        if (login) {
            http.oauth2ResourceServer(oauth -> oauth
                    .jwt(jwt -> jwt.jwtAuthenticationConverter(new RoleConverter()))
                    .authenticationEntryPoint(unauthenticated));
        } else {
            LOG.warn("Login is switched off (oms.auth-enabled=false): every caller is an administrator. Never do this on a server.");
            http.anonymous(anyone -> anyone.principal(LOCAL_USER).authorities("ROLE_" + Role.ADMIN));
        }
        return http.build();
    }

    /** Empty by default: no other web origin may call the API until it is listed. */
    @Bean
    CorsConfigurationSource corsConfigurationSource(OmsProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.corsAllowedOrigins());
        cors.setAllowedMethods(List.of("GET", "POST", "PUT"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", CorrelationFilter.HEADER));
        cors.setExposedHeaders(List.of("Location", CorrelationFilter.HEADER));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }
}
