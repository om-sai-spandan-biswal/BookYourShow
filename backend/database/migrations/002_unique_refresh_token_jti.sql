-- PostgreSQL: one persisted refresh token per JTI. Duplicate data aborts this transaction.
BEGIN;
DO $$
DECLARE
    token_table regclass := to_regclass('refresh_token');
    jti_attribute smallint;
BEGIN
    IF token_table IS NULL THEN
        RAISE EXCEPTION 'refresh_token does not exist in the current search_path';
    END IF;
    SELECT attnum INTO STRICT jti_attribute FROM pg_attribute
        WHERE attrelid = token_table AND attname = 'jti' AND NOT attisdropped;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = token_table AND contype IN ('u', 'p') AND conkey = ARRAY[jti_attribute]
    ) THEN
        EXECUTE format('ALTER TABLE %s ADD CONSTRAINT uk_refresh_token_jti UNIQUE (jti)', token_table);
    END IF;
END $$;
COMMIT;
