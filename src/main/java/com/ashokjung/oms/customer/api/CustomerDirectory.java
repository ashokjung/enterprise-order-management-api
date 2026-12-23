package com.ashokjung.oms.customer.api;

import java.util.Optional;

/** What other modules may ask about customers. */
public interface CustomerDirectory {

    /** The active customer behind this login. Fails when there is no profile or it is deactivated. */
    CustomerView requireActive(String subject);

    Optional<CustomerView> findBySubject(String subject);
}
