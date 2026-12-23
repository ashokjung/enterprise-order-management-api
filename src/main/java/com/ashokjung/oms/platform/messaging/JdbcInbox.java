package com.ashokjung.oms.platform.messaging;

import com.ashokjung.oms.shared.messaging.Inbox;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcInbox implements Inbox {

    private final JdbcTemplate jdbc;

    public JdbcInbox(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean claim(String consumer, UUID messageId) {
        return jdbc.update("insert into inbox_message (consumer, message_id) values (?, ?) on conflict do nothing",
                consumer, messageId) == 1;
    }

    @Override
    public boolean alreadyProcessed(String consumer, UUID messageId) {
        Integer found = jdbc.queryForObject("select count(*) from inbox_message where consumer = ? and message_id = ?",
                Integer.class, consumer, messageId);
        return found != null && found > 0;
    }
}
