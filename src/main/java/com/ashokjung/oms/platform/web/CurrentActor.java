package com.ashokjung.oms.platform.web;

import com.ashokjung.oms.shared.application.Actor;
import com.ashokjung.oms.shared.application.Role;
import com.ashokjung.oms.shared.domain.ForbiddenException;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Translates the security context into the application's own {@link Actor}. */
@Component
public class CurrentActor {

    private static final String PREFIX = "ROLE_";

    public Actor get() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null) {
            throw new ForbiddenException("Not signed in");
        }
        Set<Role> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a != null && a.startsWith(PREFIX))
                .map(a -> Role.valueOf(a.substring(PREFIX.length())))
                .collect(Collectors.toSet());
        return new Actor(authentication.getName(), roles);
    }
}
