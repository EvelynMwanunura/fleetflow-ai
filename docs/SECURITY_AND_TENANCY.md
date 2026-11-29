# Security and Tenant Isolation

## Authentication

Registration creates a tenant and its initial business administrator.
`POST /api/v1/auth/login` verifies a BCrypt password and issues a short-lived
HS256 JWT. The JWT is returned in an HttpOnly, SameSite=Strict cookie named
`FLEETFLOW_SESSION`, not in the JSON response. Production cookies are Secure
by default; `FLEETFLOW_COOKIE_SECURE` is intended for controlled local
development only.

The JWT references a database-backed login session. Each authenticated request
validates that the session and account remain active, so logout or tenant
deactivation revokes access before token expiry. The JWT signing key is supplied
through `FLEETFLOW_JWT_SECRET` and must contain at least 32 bytes.

Cookie-authenticated state-changing requests require CSRF protection. First
request `GET /api/v1/auth/csrf`, then send the `XSRF-TOKEN` cookie value in the
`X-XSRF-TOKEN` header. Registration, login, and invitation acceptance are
exempt because they establish or consume credentials; other unsafe methods
remain protected. Use same-origin deployment for the browser client; CORS and
cross-origin cookie configuration are not currently provided.

## Invitations

Business administrators may invite users. Fleet managers may invite drivers
and dispatchers only. Invitation tokens are generated randomly, stored as
SHA-256 hashes, emailed once, and expire after 24 hours. Acceptance is
one-time and sets the invitee's password. Configure SMTP before enabling
invitations in a deployed environment.

## Tenant isolation and roles

Tenant identity is derived from the authenticated user record, not from
client-supplied tenant IDs. Business services scope list and lookup operations
to that tenant. V4–V6 composite foreign keys additionally constrain tenant
ownership of related records. Transport-request history reads are scoped
through the owning request, and history actors are taken from the authenticated
account and constrained to the same tenant in both service and database.

The `SUPER_ADMIN` role is separate from tenant business roles and is restricted
to `/api/v1/admin/**` and vehicle endpoints. For vehicle endpoints, a platform
administrator must explicitly select an active tenant with `X-Tenant-ID`;
vehicle queries remain scoped to that tenant. Tenant users cannot use this
header to switch tenants. A platform administrator is bootstrapped only when
both `FLEETFLOW_SUPER_ADMIN_EMAIL` and `FLEETFLOW_SUPER_ADMIN_PASSWORD` are set.
Tenant administrators cannot invite a platform administrator.

Vehicle reads are permitted to business administrators, fleet managers,
dispatchers, finance users, viewers, and platform administrators. Vehicle
create, update, and delete are limited to business administrators, fleet
managers, and platform administrators. Drivers have no direct vehicle access.

Current route permissions distinguish administrators, fleet managers,
dispatchers, finance users, and viewers. Driver accounts currently have no
driver-specific assignment API or link to a driver record; they are denied
business management and finance routes until that workflow is implemented.

## Operational limitations

This implementation does not yet include MFA, password reset, email
verification, login rate limiting, refresh tokens, an audit-retention policy,
transactional email outbox, or CORS configuration. Define and review those
deployment requirements, secret rotation, SMTP delivery, database
backup/restore, and migration rollback procedures before production use. The
project is not certified or represented as production-ready solely by these
implementation changes.
