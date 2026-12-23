package com.ashokjung.oms.shared.application;

import com.ashokjung.oms.shared.domain.ForbiddenException;
import java.util.Arrays;
import java.util.Objects;
import java.util.Set;

/** The authenticated caller, independent of how it was authenticated. */
public record Actor(String subject, Set<Role> roles) {

    public Actor {
        Objects.requireNonNull(subject, "subject");
        roles = Set.copyOf(roles);
    }

    public boolean hasAny(Role... wanted) {
        return Arrays.stream(wanted).anyMatch(roles::contains);
    }

    public void requireAny(Role... wanted) {
        if (!hasAny(wanted)) {
            throw new ForbiddenException("This operation needs one of the roles " + Arrays.toString(wanted));
        }
    }
}
