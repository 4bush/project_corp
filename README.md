# Purchases — purchase request tracker

## Product
We build a purchase request tracker. People track a **purchase request** from draft to order.

## Core item
`PurchaseRequest` — one tracked item with a surrogate id (`RequestId`, UUID) and a human
business key (`PR-19`). Table: `purchase_request`.

## Status table
Statuses: `DRAFT`, `APPROVED`, `ORDERED`.

| # | From | To | Result |
| - | ---- | -- | ------ |
| 1 | DRAFT | APPROVED | allowed |
| 2 | APPROVED | ORDERED | allowed |
| 3 | DRAFT | ORDERED | **forbidden** |
| 4 | ORDERED | APPROVED | **forbidden** |

## Forbidden — why
- **DRAFT → ORDERED**: approval was skipped; money would be spent on an unapproved request.
- **ORDERED → APPROVED**: the order is already placed at the supplier; going back would lie about the state.

## Packages (arrows point inward)

```
  dto          client        handler         config
  (JSON later) (HTTP later)  (HTTP week 9)   Application, AppConfig
                                             RequestService (@Service)
       \            \            /                |
        \            \          /           injects Rule
         \            \        /
                     domain                   persistence
        RequestId  RequestStatus  RequestPolicy   RequestJdbc (JdbcTemplate)
        Rule + TransitionRule + UnapprovedCannotOrder (+ ChainRule)
        DuplicateRequest, SupplierOrderPort, OrderPlacement
                     (no Spring, no JDBC)
```

## Run
```bash
docker compose up -d        # only PostgreSQL (css/css on localhost:5432)
mvn -q verify               # tests against PostgreSQL
mvn spring-boot:run         # starts the app
```
`src/main/resources/db/schema.sql` is the hand-written schema; the tests drop and re-apply it.
The application uses `JdbcTemplate` and this SQL schema directly; it does not use JPA or
`ddl-auto`. The default `dev` profile uses the local `css` database. The `prod` profile
requires `CSS_DB_URL`, `CSS_DB_USER`, and `CSS_DB_PASSWORD` environment variables.

## HTTP API
The service exposes `POST /api/v1/purchase-requests` with a JSON body containing
`businessKey` and `title`. A successful request returns `201 Created` with its generated
UUID, `DRAFT` status, business key, and title. Retrieve it with
`GET /api/v1/purchase-requests/{id}`. Invalid input returns `400`, an unknown UUID returns
`404`, and a duplicate business key returns `409`.

OpenAPI UI: `/swagger-ui/index.html`; health check: `/actuator/health`.

## Container

Build the single-module image from the repository root:

```cmd
docker build -t purchases:local .
```

PostgreSQL must already be running on the host (`docker compose up -d`). The container
uses the existing `prod` profile and connects to that host database; it does not contain
PostgreSQL. The application initializes its existing `db/schema.sql` on startup.
The image runtime contains the packaged jar and JRE and runs as the non-root `app` user.

Run it locally from Windows Command Prompt (the JWT value below is a disposable local
example, not a production secret):

```cmd
docker run --rm -p 8080:8080 ^
  -e SPRING_PROFILES_ACTIVE=prod ^
  -e CSS_DB_URL=jdbc:postgresql://host.docker.internal:5432/css ^
  -e CSS_DB_USER=css ^
  -e CSS_DB_PASSWORD=css ^
  -e CSS_JWT_SECRET=local-only-demo-secret-do-not-use-in-production ^
  -e APP_DOWNSTREAM_BASEURL=http://host.docker.internal:9090 ^
  purchases:local
```

Then check `http://localhost:8080/actuator/health`; it should return
`{"status":"UP"}`. `/actuator/env` and `/actuator/heapdump` remain `404`.
The local Docker health check and first green Actions run are pending; a green run URL
will be added here after the workflow is pushed and completes.

## Continuous integration

GitHub Actions workflow `ci` runs `mvn -B -ntp verify` on pushes and pull requests with
PostgreSQL 16 and Temurin 21. It uses the existing `dev` profile and does not deploy or
publish an image.

## Downstream

Approval requires a budget check before the request can move from `DRAFT` to `APPROVED`.
The application sends exactly one `POST {app.downstream.base-url}/budget-checks` with
`{"requestId":"<uuid>"}` (no title). A successful 2xx response allows the status update;
the database transaction is not held open during the network call. An already approved
request still returns `409 INVALID_TRANSITION` without calling the budget service.

| Required call | Failure | HTTP response | Request row |
|---|---|---|---|
| Budget check before approval | Timeout, connection refused, 429, or 5xx | 503 `DOWNSTREAM` | Unchanged |
| Budget check before approval | Other 4xx | 422 `DOWNSTREAM_REJECTED` | Unchanged |

The outbound POST is never retried. There is no read to retry. The response and outbound
request share the correlation ID; clients may use the `pur-` prefix (for example,
`pur-8f3a2c`). Missing or invalid IDs are replaced with a UUID. A timeout/unavailable
path emits one INFO log line with the correlation ID, without the request title,
passwords, or token. The shipped signals are **logs** and in-process **metrics**; metrics
are not exposed over HTTP, so `/actuator/metrics` returns `404`.

Run the local budget stub from the repository root in another terminal:

```bash
python tools\budget-mock.py
```

It listens on port `9090` and returns `200` with an empty JSON object for
`POST /budget-checks`. It binds to all host interfaces so a local container can reach it
through `host.docker.internal`; it is a test stub, not a production service.

## Security rules (Lab 5)

The API uses stateless bearer JWTs. Sign in at `POST /api/v1/auth/login`; tokens
expire after 15 minutes. The `BUYER` role can create and read requests, while
`MANAGER` can also approve a draft with `POST /api/v1/purchase-requests/{id}/approve`.

| Action | BUYER | MANAGER | No token |
|---|---|---|---|
| POST /api/v1/auth/login | anyone | anyone | allowed |
| Create and read purchase requests | yes | yes | 401 |
| POST /api/v1/purchase-requests/{id}/approve | 403 | yes | 401 |
| GET /api/me | yes | yes | 401 |
| GET /actuator/health | anyone | anyone | allowed |
| Swagger UI and /v3/api-docs/** | anyone | anyone | allowed |
| Anything else | 403 | 403 | 401 |

`401` responses use code `UNAUTHENTICATED`; `403` responses use code `FORBIDDEN`.
Both return a JSON body with `code`, `message`, and `correlationId`. The unexposed
`/actuator/env`, `/actuator/heapdump`, and `/actuator/metrics` endpoints return `404`.

Run the app locally with the `dev` profile:

```bash
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

The dev-only accounts are `buyer-dev` / `buyer-pass` (`BUYER`) and
`manager-dev` / `manager-pass` (`MANAGER`). Open the Purchases sign-in page at
`http://localhost:8080/`.
