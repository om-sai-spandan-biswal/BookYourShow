These are manual PostgreSQL migrations; this project does not currently configure Flyway or Liquibase.

For an existing database, apply `001_share_user_roles.sql` during a maintenance window before deploying the shared-role mapping:

```bash
psql "$DB_URL" -v ON_ERROR_STOP=1 -f database/migrations/001_share_user_roles.sql
```

`DB_URL` in this command must be a PostgreSQL connection URI understood by `psql`, rather than a JDBC URL. Use your normal deployment credentials and schema search path.

The migration removes uniqueness on `role_id` alone, keeps all users and role assignments, and enforces uniqueness of `(user_id, role_id)`. It discovers generated constraint/index names and can be rerun. Its DDL takes database locks. If existing duplicate assignments prevent the new constraint, the transaction fails without deleting data.

Hibernate's `ddl-auto: update` does not reliably remove old uniqueness constraints when changing `@OneToMany` to `@ManyToMany`. Fresh databases generated with the new mapping do not need this migration.

For atomic refresh-token rotation, also apply `002_unique_refresh_token_jti.sql` before deployment:

```bash
psql "$DB_URL" -v ON_ERROR_STOP=1 -f database/migrations/002_unique_refresh_token_jti.sql
```

It enforces one stored token per JTI, preserves all token records, and can be rerun. Existing duplicate JTIs cause the migration to fail; investigate those records rather than automatically deleting sessions. Fresh Hibernate-generated schemas already have this constraint.

Before deploying booking expiration to an existing database, apply `003_booking_expiration.sql`:

```bash
psql "$DB_URL" -v ON_ERROR_STOP=1 -f database/migrations/003_booking_expiration.sql
```

This adds/backfills `expiry_at` using the original creation time plus ten minutes, enforces its non-null constraint, and indexes expiration scans. Existing pending bookings older than ten minutes become eligible for cancellation on the next scheduler run. Confirmed and cancelled bookings are excluded. The script preserves any expiry timestamps already present.

The scheduler runs every 30 seconds by default (`booking.expiration.check-interval`, an ISO-8601 duration) and can be disabled with `booking.expiration.enabled=false`. It scans expired PENDING bookings in pages of 100 and cancels each in its own transaction. A failed booking is logged and retried on the next run. Already cancelled bookings are never used to release seats again.
