package com.ashokjung.oms.platform.web;

import com.ashokjung.oms.shared.application.Role;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Reads roles from Keycloak's {@code realm_access.roles} or a plain {@code roles} claim. Unknown roles are ignored. */
public class RoleConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<String> names = new HashSet<>();
        if (jwt.getClaim("realm_access") instanceof Map<?, ?> realm) {
            collect(realm.get("roles"), names);
        }
        collect(jwt.getClaim("roles"), names);
        Set<String> known = Arrays.stream(Role.values()).map(Enum::name).collect(Collectors.toSet());
        List<GrantedAuthority> authorities = new ArrayList<>();
        names.stream().filter(known::contains).sorted().forEach(name -> authorities.add(new SimpleGrantedAuthority("ROLE_" + name)));
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }

    private static void collect(Object claim, Set<String> into) {
        if (claim instanceof Collection<?> values) {
            values.forEach(value -> into.add(String.valueOf(value)));
        }
    }
}
