Run the complete suite from `backend`:

```bash
mvn test
```

The build loads Mockito as a Java agent so tests work on Java 25 without dynamic self-attachment. H2 is a test-only dependency. The `test` Spring profile uses an in-memory database and a test JWT secret; the application smoke test explicitly activates this profile.

Service unit tests use JUnit 5 and Mockito for all implementations in the auth, booking, movie, show, theater, and user modules, plus `SecurityUserDetailsService`. They exercise successful operations, missing resources, rejected state changes, ownership checks, token validation, and refresh token rotation. The payment module currently has no service implementation or custom repository method.

Repository tests execute actual Spring Data queries using `@DataJpaTest` with rollback after each test. They cover every declared custom or derived repository method; inherited `JpaRepository` operations are exercised through fixtures rather than separately tested. Show tests include overlap boundaries, case-insensitive search, distinct results, pagination, filtering, and ordering. Show-seat tests cover status filtering, requested IDs, and pessimistic locking. `ShowSeatLockingTest` uses two independent transactions to verify blocking and exclusion of an already booked seat.

`findAndLockAvailableShowSeats` locks AVAILABLE seats for booking creation; `findAndLockLockedShowSeats` locks LOCKED seats for confirmation. Database tests run against H2; PostgreSQL-specific locking behavior still requires a PostgreSQL integration environment.

Existing behavior is preserved: `deleteScreen` sets `active` to true, while `clearResponseCookie` now expires the refresh cookie immediately and preserves its security attributes.

`BookingConcurrencyTest` exercises the real transactional booking service for competing cancellations, confirmation versus cancellation in both orders, repeated confirmation, and cancellation after rebooking. `UserRepositoryTest` verifies shared roles survive deleting another user. Existing PostgreSQL databases need the migration documented in `database/migrations/README.md`.

`RefreshTokenRotationTest` verifies persisted revocation, replay rejection, rollback on signing failure, competing rotations, and logout winning a race with refresh. The tests run with real service transactions and H2; existing PostgreSQL databases need `002_unique_refresh_token_jti.sql`.

`BookingExpirationSchedulerTest` covers scanning, keyset pagination, and continuing after one booking fails. `BookingConcurrencyTest` also covers expiry racing with confirmation, repeated expiry, and preserving rebooked seats. The scheduled job is disabled in the test profile; tests invoke it directly.
