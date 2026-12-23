package com.ashokjung.oms.platform.persistence;

import com.ashokjung.oms.shared.application.IdempotencyStore;
import com.ashokjung.oms.shared.domain.BusinessRuleException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * The insert waits when another transaction holds the same key, and sees that transaction's row once it commits. Two
 * simultaneous identical requests therefore create exactly one resource.
 */
@Repository
public class JdbcIdempotencyStore implements IdempotencyStore {

    private record Claim(String requestHash, UUID resourceId) {
    }

    private final JdbcTemplate jdbc;

    public JdbcIdempotencyStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public UUID claim(String scope, String key, String requestHash, UUID newResourceId) {
        int inserted = jdbc.update("""
                insert into idempotency_key (scope, key, request_hash, resource_id) values (?, ?, ?, ?)
                on conflict do nothing""", scope, key, requestHash, newResourceId);
        if (inserted == 1) {
            return newResourceId;
        }
        List<Claim> claims = jdbc.query("select request_hash, resource_id from idempotency_key where scope = ? and key = ?",
                (rs, row) -> new Claim(rs.getString(1), rs.getObject(2, UUID.class)), scope, key);
        Claim claim = claims.getFirst();
        if (!claim.requestHash().equals(requestHash)) {
            throw new BusinessRuleException("idempotency-key-reused", "This Idempotency-Key was used for a different request");
        }
        return claim.resourceId();
    }
}
