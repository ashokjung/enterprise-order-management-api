package com.ashokjung.oms.shared.messaging;

import java.util.UUID;

/** Port to the table of processed messages. */
public interface Inbox {

    /** Records the message as processed by this consumer; false when it already was. Joins the current transaction. */
    boolean claim(String consumer, UUID messageId);

    boolean alreadyProcessed(String consumer, UUID messageId);
}
