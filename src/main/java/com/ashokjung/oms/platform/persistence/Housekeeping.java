package com.ashokjung.oms.platform.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Deletes bookkeeping rows that no redelivery or retry can still need. */
@Component
public class Housekeeping {

    private final JdbcTemplate jdbc;

    public Housekeeping(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Scheduled(cron = "${oms.housekeeping-cron:0 15 3 * * *}")
    public void purge() {
        jdbc.update("delete from outbox_message where published_at < now() - interval '7 days'");
        jdbc.update("delete from inbox_message where processed_at < now() - interval '30 days'");
        jdbc.update("delete from idempotency_key where created_at < now() - interval '30 days'");
    }
}
