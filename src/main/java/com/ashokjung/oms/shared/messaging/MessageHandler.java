package com.ashokjung.oms.shared.messaging;

public interface MessageHandler {

    /** Name of the consuming module; also the suffix of its queue. */
    String consumer();

    void handle(Envelope envelope);
}
