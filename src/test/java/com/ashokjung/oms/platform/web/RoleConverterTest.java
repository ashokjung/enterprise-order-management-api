package com.ashokjung.oms.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class RoleConverterTest {

    private static List<String> roles(Map<String, Object> claims) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none").subject("alice").claims(c -> c.putAll(claims)).build();
        AbstractAuthenticationToken token = new RoleConverter().convert(jwt);
        assertThat(token.getName()).isEqualTo("alice");
        return token.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    void readsKeycloakAndPlainRolesAndDropsUnknownOnes() {
        assertThat(roles(Map.of("realm_access", Map.of("roles", List.of("ADMIN", "offline_access"))))).containsExactly("ROLE_ADMIN");
        assertThat(roles(Map.of("roles", List.of("CUSTOMER", "customer", "ROOT")))).containsExactly("ROLE_CUSTOMER");
        assertThat(roles(Map.of("roles", "ADMIN"))).isEmpty();
    }
}
