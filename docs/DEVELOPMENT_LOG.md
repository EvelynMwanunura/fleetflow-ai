
# Development Log

## 2026-11-22 — PostgreSQL persistence and Flyway baseline

- PostgreSQL 19 is installed and running locally at `localhost:5432`.
- Created and verified the `fleetflow` database.
- Kept the PostgreSQL JDBC driver and added Spring Boot Flyway plus the PostgreSQL Flyway database module.
- Added the initial `vehicles` table migration.
- Configured the default application profile for PostgreSQL, Flyway, and Hibernate schema validation. Credentials are supplied through environment variables.
- Added an H2 PostgreSQL-compatibility test profile.
- Verified that Flyway successfully applied migration V1 and Hibernate schema validation passed.
- Verified the `vehicles` table and Flyway migration history in PostgreSQL.
- Tests: `.\mvnw.cmd test` — 23 passed, 0 failures, 0 errors; build succeeded.

## 2026-11-22 — Vehicle Management backend

- Implemented the Vehicle entity, repository, service, and REST controller.
- Added CRUD endpoints under `/api/v1/vehicles`.
- Added vehicle registration normalization and duplicate-registration checks.
- Added custom vehicle year validation, approved vehicle type and status validation, and nonnegative checks for optional capacity and mileage.
- Added centralized exception handling for validation errors (400), missing vehicles (404), and duplicate registrations (409).
- Verified API operations manually: create (201), retrieve, update, and delete (204).
- Verified duplicate registration returns HTTP 409.
- Verified invalid vehicle data returns HTTP 400.
- Verified requests for nonexistent vehicles return HTTP 404.
- Added service unit tests and controller tests.
- Automated test results: 23 passed, 0 failures, 0 errors, 0 skipped.

## 2026-11-28 — PostgreSQL integration testing

- Added an isolated PostgreSQL integration test configuration.
- Created `fleetflow_test` as a separate test database.
- Added `VehiclePostgresIntegrationTest`, opt-in with `-Dfleetflow.postgres.integration=true`.
- Verified Flyway migrations and Hibernate schema validation successfully ran against PostgreSQL.
- Successfully saved and retrieved a vehicle from PostgreSQL; test cleanup was performed.
- Normal H2 test suite: 23 passed, 0 failures, 0 errors.
- PostgreSQL integration test: 1 passed, 0 failures, 0 errors.
- No production application code or existing migrations were changed.

## 2026-11-28 — Vehicle database integrity

- Added V2 Flyway migrations for PostgreSQL and H2; V1 remains unchanged.
- Added database CHECK constraints for vehicle type, status, year (1900–2100), capacity, and mileage.
- Added case-insensitive, trimmed registration uniqueness and a preflight that aborts PostgreSQL migration if existing registrations collide.
- Kept the service duplicate pre-check and translate only SQLSTATE 23505 violations of `uq_vehicles_registration_number_normalized` to HTTP 409.
- Corrected the unrelated CHECK violation integration case to use JDBC directly, bypassing entity Bean Validation; added a service-path test for a Java-valid value rejected by the database.
- Verified the normal H2 suite: 33 tests, 0 failures, 0 errors, 6 skipped.
- The latest opt-in PostgreSQL run did not complete: all 6 integration test contexts failed to connect because PostgreSQL rejected the `postgres` password. No PostgreSQL migration or integration assertions ran.

## 2026-11-28 — Vehicle concurrency and data consistency

- Addressed lost updates by adding JPA optimistic locking with a version field on vehicles.
- Exposed `version` in vehicle JSON responses and require clients to submit the expected version in every PUT request. New vehicles receive their initial version from persistence; missing versions return HTTP 400 and stale versions return HTTP 409.
- Added V3 migrations for PostgreSQL and H2 to add `vehicles.version BIGINT NOT NULL DEFAULT 0`; existing rows are backfilled to version 0. V1 and V2 were not modified.
- Added tests for version validation, stale-update and optimistic-lock exception handling, HTTP response shapes, H2 migration/backfill, version increments, and a PostgreSQL concurrency scenario using two independent transactions.
- Normal backend suite: 43 tests, 0 failures, 0 errors, 7 skipped; build succeeded.
- The opt-in PostgreSQL suite was attempted: 7 tests, 0 assertion failures, 7 errors. PostgreSQL rejected authentication for user `postgres` during Flyway connection setup, so no PostgreSQL migrations or integration assertions ran.
- Outstanding: rerun the opt-in PostgreSQL suite with working `DB_USERNAME` and `DB_PASSWORD` environment variables to verify the PostgreSQL migration and real concurrent-update scenario.

## 2026-11-28 — Tenant-aware fleet operations and authentication

- Added tenant registration, login/logout, database-backed sessions, role-based API access, one-time email invitations, and a platform-admin bootstrap controlled by environment variables.
- Kept JWTs in HttpOnly, Secure-by-default, SameSite=Strict cookies rather than response JSON. Added a CSRF cookie/header flow for state-changing cookie-authenticated requests.
- Added V4 migrations for PostgreSQL and H2 covering tenant/authentication tables, drivers, customers, transport requests and history, trips, deliveries, maintenance, fuel, expenses, and invoices. Existing vehicles are preserved and assigned to the `legacy` tenant; V1–V3 remain unchanged.
- Added tenant-aware composite database foreign keys and tenant-scoped service queries, including registration uniqueness per tenant. Added pessimistic row locking around dispatch and state transitions where concurrent operations could violate fleet state.
- Added service/API coverage for login, logout, role restrictions, CSRF, invitation acceptance, tenant-scoped access, V4 migration/backfill, dispatch and delivery lifecycle, maintenance/fuel calculations, and currency-separated profitability.
- Added API, database, security/tenancy, and local-development documentation; updated the project status in the README.
- Normal backend suite: 53 tests, 0 failures, 0 errors, 7 skipped; build succeeded.
- The opt-in PostgreSQL suite was attempted: 7 tests, 0 assertion failures, 7 errors. PostgreSQL rejected authentication for user `postgres` before Flyway could connect; no PostgreSQL migrations or integration assertions ran.
- Outstanding before production use: rerun PostgreSQL verification with working credentials, and plan MFA, password reset, email verification, login rate limiting, token refresh, CORS/cross-origin deployment, security review, backup/restore, and migration rollback procedures.

## 2026-11-29 — Vehicle permissions and invoice customer integrity

- Restricted vehicle creation, updates, and deletion to `SUPER_ADMIN`,
  `BUSINESS_ADMIN`, and `FLEET_MANAGER`; vehicle reads remain available to
  tenant administrators, fleet managers, dispatchers, finance users, viewers,
  and platform administrators. Drivers have no direct vehicle access.
- Added explicit `X-Tenant-ID` selection for platform administrator vehicle
  requests. The selected tenant must be active, and tenant users cannot use the
  header to switch tenants.
- Invoice creation now verifies that an optional trip belongs to the selected
  tenant and that its transport request belongs to the invoice customer.
  Customer/trip mismatches return HTTP 409; missing or cross-tenant references
  return HTTP 404.
- Added V5 PostgreSQL and H2 migrations. Trips now store their transport
  request's customer, and composite foreign keys enforce that an invoice's
  customer matches its referenced trip. Existing mismatches cause migration
  failure rather than silent invoice changes. V1–V4 remain unchanged.
- Added vehicle permission-matrix integration coverage, invoice service tests
  for valid, mismatched, cross-tenant, and missing references, and an H2
  database test proving the composite constraint rejects mismatched invoices.
- Targeted tests: 24 passed, 0 failures, 0 errors.
- Normal H2 suite: 62 tests, 0 failures, 0 errors, 7 opt-in PostgreSQL tests
  skipped; build succeeded.
- Opt-in PostgreSQL suite: 61 tests, 0 assertion failures, 7 errors, 0 skipped.
  The PostgreSQL integration context could not authenticate, so Flyway did not
  connect and no PostgreSQL migration or integration assertions ran.

## 2026-11-29 — Backend data integrity remediation

- Vehicle deletion now checks tenant-scoped trip, maintenance, and fuel
  references and returns a conflict rather than deleting vehicles with
  dependent operational records. Database foreign-key violations are mapped
  narrowly to conflicts; unused vehicles can still be deleted.
- Cancelling a planned trip now preserves its delivery record and details while
  changing a pending delivery to `CANCELLED`. Delivery operations lock and
  validate the trip state, preventing confirmation or completion after
  cancellation.
- Added narrow conflict handling for known duplicate constraints across
  vehicle registrations, tenant slugs, account emails, drivers, customers,
  invoices, trips, and invitations. Unrelated database failures are not
  translated to duplicate conflicts.
- Registration normalization now trims ASCII whitespace and folds case in
  application writes. V6 H2 and PostgreSQL migrations preflight collisions and
  add matching tenant-scoped normalized uniqueness without rewriting existing
  registrations.
- Corrected the H2 V4 legacy unique-constraint discovery to use H2 catalog
  metadata instead of the generated `CONSTRAINT_A6` name. Added V6 constraints
  for deterministic tenant/account uniqueness, cancelled delivery status, and
  same-tenant history actors. Existing registration or history conflicts abort
  migration rather than modifying data.
- Added checks/tests for vehicle deletion dependencies, cancellation lifecycle,
  duplicate conflicts, registration normalization, V4 generated-constraint
  name variation, V6 migration and data preservation, and tenant-aware history.
- Fixed H2 constraint-name parsing for the `PUBLIC.<constraint> INDEX ...`
  format and corrected a cancellation test's persistence-context cache after
  setting historical delivery details directly through JDBC.
- Focused regression tests: 2 passed, 0 failures, 0 errors.
- Complete H2 suite: 86 tests, 0 failures, 0 errors, 7 opt-in PostgreSQL tests
  skipped; build succeeded.
- Opt-in PostgreSQL suite: 86 tests, 0 assertion failures, 7 errors, 0 skipped.
  PostgreSQL rejected authentication for user `postgres` during Flyway
  connection setup. No PostgreSQL migration or integration assertions ran.
- Outstanding: rerun PostgreSQL verification with valid environment-provided
  credentials. The H2 V4 correction changes its Flyway checksum; existing
  persistent H2 databases that recorded the prior V4 checksum require a
  deliberate Flyway repair/recreation plan before upgrade.

## 2026-11-29 — Final core backend lifecycle remediation

- Closed the unsafe direct transport-request status lifecycle. The
  status-only endpoint now permits cancellation only for an unassigned
  `REQUESTED` order; dispatch, start, complete and cancel remain the supported
  orchestration for trip-backed requests.
- Added tenant-scoped `GET /api/v1/trips/{tripId}/delivery` retrieval.
  Cross-tenant and missing delivery/trip lookups return not-found responses,
  and cancelled deliveries preserve their existing detail fields.
- Made driver updates and deactivation use pessimistic tenant-scoped row
  locking consistently with dispatch. Active-trip deactivation remains
  conflict-protected.
- Vehicle updates now use pessimistic locking where available, reject mileage
  decreases, and prevent ordinary updates from returning a vehicle to
  `AVAILABLE` or `INACTIVE` while it has an active trip or maintenance record.
  Trip completion preserves an explicitly inactive vehicle rather than
  overwriting it.
- Aligned vehicle and financial DTO validation with database boundaries:
  registration, make and model lengths; decimal integer/fraction limits;
  and invoice due-date consistency are now field-level 400 candidates rather
  than persistence failures.
- Updated [API.md](API.md) and [LOCAL_DEVELOPMENT.md](LOCAL_DEVELOPMENT.md)
  for delivery retrieval, lifecycle rules, validation and same-origin React
  proxy guidance. No wildcard credentialed CORS was introduced.
- Added focused lifecycle, direct-status, delivery retrieval, driver
  deactivation and vehicle state/mileage tests. No V1–V6 migration was modified
  and no V7 migration was required for these service, validation and API changes.
- Complete H2 suite: 90 tests, 0 failures, 0 errors, 7 opt-in PostgreSQL tests
  skipped; build succeeded.
- Focused final lifecycle and transaction regression run: 51 tests, 0 failures,
  0 errors.
- Opt-in PostgreSQL suite: 90 tests, 0 assertion failures, 7 errors, 0 skipped.
  The integration context failed before Flyway initialization because
  PostgreSQL rejected authentication for the configured `postgres` user.
  No PostgreSQL migration or integration assertions ran.
- Remaining limitations: PostgreSQL verification requires working
  environment-provided credentials; persistent H2 V4 checksum repair remains
  an operational decision; and production MFA, password reset, rate limiting,
  CORS/deployment hardening, monitoring and backup procedures remain outside
  the core backend implementation.

## 2026-11-29 — Successful PostgreSQL integration verification

- Ran the opt-in PostgreSQL suite with working environment-provided database
  credentials. This result supersedes the earlier 29 November authentication
  failures in this log, which occurred before Flyway initialization or
  PostgreSQL integration assertions ran.
- Maven result: `BUILD SUCCESS`.
- Complete test result: 90 tests, 0 failures, 0 errors, 0 skipped.
- All 6 `VehiclePostgresIntegrationTest` cases executed successfully.
- Flyway validated all 6 migrations and reported PostgreSQL schema version 6.
- The `concurrentUpdatesWithSameVersionAllowOnlyOneCommit` concurrency test
  passed.
- The PostgreSQL database constraint and duplicate-handling tests passed.
- This verification confirms the implementation milestone; it does not make
  the application production-ready.
