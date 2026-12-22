CREATE TABLE IF NOT EXISTS idempotency_keys (
                                  user_id BIGINT NOT NULL,
                                  idempotency_key UUID NOT NULL,
                                  request_hash VARCHAR(64) NOT NULL,
                                  response_status INTEGER,
                                  response_body TEXT,
                                  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  expires_at TIMESTAMPTZ NOT NULL DEFAULT (
                                              CURRENT_TIMESTAMP + INTERVAL '24 hours'
                                      ),

                                  PRIMARY KEY (user_id, idempotency_key),

                                  CONSTRAINT idempotency_user_fk
                                      FOREIGN KEY (user_id)
                                          REFERENCES users (id)
                                          ON DELETE CASCADE,

                                  CONSTRAINT idempotency_response_check
                                      CHECK (
                                          (response_status IS NULL AND response_body IS NULL)
                                              OR
                                          (response_status IS NOT NULL AND response_body IS NOT NULL)
                                          )
);

CREATE INDEX IF NOT EXISTS idempotency_expires_at_idx
    ON idempotency_keys (expires_at);