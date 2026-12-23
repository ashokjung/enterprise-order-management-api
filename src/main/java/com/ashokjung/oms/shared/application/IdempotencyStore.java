package com.ashokjung.oms.shared.application;

import com.ashokjung.oms.shared.domain.BusinessRuleException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** Remembers which resource an idempotency key created. Must be called inside the transaction that creates it. */
public interface IdempotencyStore {

    /**
     * Claims the key for {@code newResourceId}, or returns the id that an earlier identical request created.
     *
     * @throws BusinessRuleException when the key was used before with a different request
     */
    UUID claim(String scope, String key, String requestHash, UUID newResourceId);

    /** Refuses keys that are too short to be unique or too long to store. */
    static String requireValid(String key) {
        if (key.isBlank() || key.length() < 8 || key.length() > 100) {
            throw new BusinessRuleException("invalid-idempotency-key", "Idempotency-Key must have 8 to 100 characters");
        }
        return key;
    }

    static String hash(Object request) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(request.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
