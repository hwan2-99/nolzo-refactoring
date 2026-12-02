SET @drop_reservation_idempotency_index_sql = (
    SELECT IF(
        COUNT(*) > 0,
        'ALTER TABLE reservation DROP INDEX uk_reservation_idempotency_key',
        'SELECT 1'
    )
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = 'reservation'
      AND index_name = 'uk_reservation_idempotency_key'
);

PREPARE drop_reservation_idempotency_index_statement
    FROM @drop_reservation_idempotency_index_sql;
EXECUTE drop_reservation_idempotency_index_statement;
DEALLOCATE PREPARE drop_reservation_idempotency_index_statement;
