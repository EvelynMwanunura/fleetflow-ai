# API Reference

All business endpoints are under `/api/v1`. Unless noted otherwise, they
require an authenticated account and operate within that account's tenant.
Paginated list routes use Spring Data's page response shape and accept
`page`, `size`, and `sort` query parameters.

## Authentication

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/auth/csrf` | Issue the CSRF cookie; send its value in `X-XSRF-TOKEN` for unsafe requests |
| `POST` | `/api/v1/auth/register` | Create an organization and initial business administrator |
| `POST` | `/api/v1/auth/login` | Authenticate and set the HttpOnly `FLEETFLOW_SESSION` cookie |
| `GET` | `/api/v1/auth/me` | Return the current authenticated user's summary |
| `POST` | `/api/v1/auth/logout` | Revoke the current session and expire its cookie |
| `POST` | `/api/v1/auth/invitations` | Invite a permitted tenant role |
| `POST` | `/api/v1/auth/invitations/accept` | Accept a one-time email invitation |

Registration accepts `tenantName`, lowercase URL-safe `tenantSlug`, `email`,
`displayName`, and a 12–72 character `password`. Login accepts `email` and
`password`. Successful login returns user information in JSON; it does not
return the JWT in the body.

`GET /api/v1/auth/me` requires a valid authenticated session cookie and returns
the current `UserSummary` (`id`, `email`, `displayName`, `role`, and
`tenantId`). Missing, expired, revoked, or inactive sessions return HTTP 401.
The response does not include credentials or session tokens.

## Vehicles

| Method | Path | Purpose |
|---|---|---|
| `GET` | `/api/v1/vehicles` | List this tenant's vehicles |
| `GET` | `/api/v1/vehicles/{id}` | Retrieve a tenant-owned vehicle |
| `POST` | `/api/v1/vehicles` | Create a vehicle |
| `PUT` | `/api/v1/vehicles/{id}` | Update a vehicle using optimistic concurrency |
| `DELETE` | `/api/v1/vehicles/{id}` | Delete a vehicle |

Vehicle reads are available to `SUPER_ADMIN`, `BUSINESS_ADMIN`,
`FLEET_MANAGER`, `DISPATCHER`, `FINANCE`, and `VIEWER`. Create, update, and
delete are limited to `SUPER_ADMIN`, `BUSINESS_ADMIN`, and `FLEET_MANAGER`;
drivers cannot access vehicle endpoints.

Tenant users continue to operate only on their own tenant's vehicles. A
platform administrator must provide an active tenant ID with the
`X-Tenant-ID` header on each vehicle request. This header does not allow
tenant users to switch tenants.

Vehicle deletion returns HTTP 409 when trips, maintenance records, or fuel
transactions refer to it. Keep the vehicle and set its status to `INACTIVE`
when operational history must be retained.

Vehicle responses include a server-managed `version`. Every PUT body must
include the version last read by the client. A stale version returns 409; a
missing version returns 400. The server does not copy a client version into a
managed entity.

Example update:

```json
{
  "version": 3,
  "registrationNumber": "ABC-123",
  "make": "Example",
  "model": "Van",
  "yearOfManufacture": 2024,
  "vehicleType": "VAN",
  "capacity": 1200.0,
  "currentMileage": 45000.0,
  "status": "AVAILABLE"
}
```

## Fleet operations

| Resource | Routes |
|---|---|
| Drivers | `GET/POST /api/v1/drivers`; `GET/PUT/DELETE /api/v1/drivers/{id}` |
| Customers | `GET/POST /api/v1/customers`; `GET/PUT/DELETE /api/v1/customers/{id}` |
| Transport requests | `GET/POST /api/v1/transport-requests`; `GET /{id}`; `PUT /{id}/status`; `GET /{id}/history` |
| Trips | `GET/POST /api/v1/trips`; `GET /{id}`; `POST /{id}/start`, `/complete`, or `/cancel` |
| Delivery | `GET/POST /api/v1/trips/{tripId}/delivery` |
| Maintenance | `GET/POST /api/v1/maintenance`; `PATCH /{id}/status` |
| Fuel | `GET/POST /api/v1/fuel`; `GET /vehicles/{vehicleId}/consumption` |

Dispatch creates a trip from a requested transport request and checks tenant
ownership, driver licence validity and availability, vehicle availability and
capacity, active assignments, and active maintenance. Request and trip status
changes are validated by the service layer. Only planned trips can be
cancelled. Cancellation changes an existing pending delivery to `CANCELLED`
without deleting its record or existing details; delivery confirmation and
trip completion are rejected after cancellation.

The transport-request status route is intentionally limited to cancelling an
unassigned request in `REQUESTED` status. Assigned, in-progress, completed,
and cancelled requests must use the trip lifecycle through dispatch, start,
complete, and cancel operations. Directly changing a request to `ASSIGNED`,
`IN_PROGRESS`, or `COMPLETED` returns HTTP 409. A cancelled request cannot be
assigned or dispatched again.

The delivery read route is tenant-scoped and returns 404 for a missing,
cross-tenant, or inaccessible trip/delivery. It exposes status and
proof-document metadata, including `proofDocumentKey`; the key is a
backend/application reference rather than an uploaded file URL. File storage
and upload functionality remain outside the core API.

## Finance and administration

| Resource | Routes |
|---|---|
| Trip expenses | `GET/POST /api/v1/finance/expenses` |
| Invoices | `GET/POST /api/v1/finance/invoices`; `PATCH /{id}/status` |
| Trip profitability | `GET /api/v1/reports/trips/{tripId}/profitability` |
| Tenant administration | `GET /api/v1/admin/tenants`; `PATCH /{tenantId}/deactivate` |

Profitability is reported separately for each currency; amounts in different
currencies are not combined. Tenant administration is restricted to the
platform administrator. An invoice's trip, when supplied, must belong to the
selected customer; a mismatch returns HTTP 409.

## Errors

Validation errors use HTTP 400 with `error`, `message`, and optional
`fieldErrors`. Missing resources return 404, duplicate/conflicting operations
return 409, unauthenticated requests return 401, and forbidden roles return
403. The HTTP status and JSON error body are the authoritative result.

Vehicle registration numbers, makes, and models use bounded request
validation. Financial and measurement values use `BigDecimal`; currency codes
must be valid three-letter uppercase ISO 4217 values and are not converted or
combined by profitability reporting. Invoice due dates cannot precede issue
dates.

Date and time fields use JSON ISO-8601 offset-date-time values. For local React
development, expose the browser application and the Spring Boot API on the same
origin through a development proxy. Do not enable wildcard credentialed CORS.
