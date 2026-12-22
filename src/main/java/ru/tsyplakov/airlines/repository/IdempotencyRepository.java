package ru.tsyplakov.airlines.repository;

import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class IdempotencyRepository {

    private final JdbcTemplate jdbcTemplate;

    public IdempotencyRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record IdempotencyRecord(
            String requestHash, Integer responseStatus, String responseBody) {}

    public IdempotencyRecord claim(Long userId, UUID key, String requestHash) {

        jdbcTemplate.update(
                """
                DELETE FROM idempotency_keys
                WHERE user_id = ?
                  AND idempotency_key = ?
                  AND expires_at <= CURRENT_TIMESTAMP
                """,
                userId,
                key);

        return Objects.requireNonNull(
                jdbcTemplate.queryForObject(
                        """
                        INSERT INTO idempotency_keys (
                            user_id,
                            idempotency_key,
                            request_hash
                        )
                        VALUES (?, ?, ?)
                        ON CONFLICT (user_id, idempotency_key)
                        DO UPDATE SET
                            idempotency_key = EXCLUDED.idempotency_key
                        RETURNING
                            request_hash,
                            response_status,
                            response_body
                        """,
                        (rs, rowNum) ->
                                new IdempotencyRecord(
                                        rs.getString("request_hash"),
                                        rs.getObject("response_status", Integer.class),
                                        rs.getString("response_body")),
                        userId,
                        key,
                        requestHash));
    }

    public void complete(Long userId, UUID key, int status, String responseBody) {

        jdbcTemplate.update(
                """
                UPDATE idempotency_keys
                SET response_status = ?,
                    response_body = ?
                WHERE user_id = ?
                  AND idempotency_key = ?
                """,
                status,
                responseBody,
                userId,
                key);
    }

    public int deleteExpired() {
        return jdbcTemplate.update(
                """
                DELETE FROM idempotency_keys
                WHERE expires_at <= CURRENT_TIMESTAMP
                """);
    }
}
