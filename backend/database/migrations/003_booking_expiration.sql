-- PostgreSQL: backfill the existing ten-minute booking hold before enforcing expiry_at.
BEGIN;
ALTER TABLE booking ADD COLUMN IF NOT EXISTS expiry_at timestamp(6);
UPDATE booking SET expiry_at = COALESCE(created_at, LOCALTIMESTAMP) + INTERVAL '10 minutes'
WHERE expiry_at IS NULL;
ALTER TABLE booking ALTER COLUMN expiry_at SET NOT NULL;
CREATE INDEX IF NOT EXISTS idx_booking_expiration ON booking (status, expiry_at, id);
COMMIT;
