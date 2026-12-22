# Cargo Automation Backend

Spring Boot API for a cargo automation project. Customers create and track their own shipments, staff manage acceptance and delivery, and admins manage staff and view shipment reports.

A short demo of the user interface is in the [frontend README](https://github.com/MirayBozdogan/cargo-automation-frontend#preview).

## Technologies

Java 21, Spring Boot 4.1.0, Spring Security, Spring Data JPA, PostgreSQL, Flyway, BCrypt and JJWT. The Maven Wrapper and a Docker Compose setup are included.

Frontend: [cargo-automation-frontend](https://github.com/MirayBozdogan/cargo-automation-frontend).

## Architecture

```mermaid
flowchart TB
    user(["Customer / Staff / Admin<br/>browser"])

    subgraph FE["Frontend · Next.js · :3000"]
        direction LR
        pages["App Router pages"]
        client["lib/api.ts<br/>Axios, withCredentials"]
    end

    subgraph BE["Backend · Spring Boot · :8080"]
        direction LR
        security["Spring Security<br/>CORS + JwtAuthenticationFilter"]
        controllers["Controllers<br/>auth, users, staff, shipment, reports"]
        services["Services<br/>ownership, roles, pricing, status rules"]
        repos["Spring Data JPA repositories"]
        security --> controllers --> services --> repos
    end

    db[("PostgreSQL<br/>schema managed by Flyway")]

    user --> pages --> client
    client -- "JSON over HTTP<br/>HttpOnly session cookie" --> security
    repos --> db
```

Every request passes through the security filter first. It reads the JWT from the `cargo_session` cookie, loads the account from the database and rejects inactive accounts, so role or status changes take effect immediately. Business rules (who may see a shipment, which status change is allowed, the price) live in the services; the frontend only hides links it knows the user cannot use.

## Roles

| Role | Main permissions |
| --- | --- |
| `USER` | Register, sign in, read own profile, add own addresses, create and track own shipments |
| `STAFF` | View customers, create shipments on their behalf, view operations, accept and prepare shipments, assign couriers |
| `ADMIN` | Staff operations, staff management and aggregate shipment reports |

Courier is an assignment to an active `STAFF` account, not a separate role. Delivery can be recorded by the assigned staff member or an admin. The assigned courier must still be active. Public registration always creates a `USER`; roles cannot be chosen through registration.

## Quick start with Docker

Requirements: Git and Docker (Docker Desktop on macOS/Windows). Java and PostgreSQL do not need to be installed.

```sh
git clone https://github.com/MirayBozdogan/cargo-automation-backend.git
cd cargo-automation-backend
cp .env.example .env
```

Fill in `.env`: a local database password, a JWT key from `openssl rand -base64 32` and, for the first admin, `DEV_ADMIN_EMAIL` / `DEV_ADMIN_PASSWORD` (at least 12 characters). Then:

```sh
docker compose up --build
```

This starts PostgreSQL, Mailpit (a local mail catcher, inbox at `http://localhost:8025`) and the backend at `http://localhost:8080` with the `dev` profile: Flyway creates the tables, loads the sample data and the first admin is created. Data is kept in the `pgdata` Docker volume across restarts; `docker compose down -v` deletes it. The database is also reachable from the host on `localhost:5433` (change with `DB_HOST_PORT`). Keep `.env` out of Git.

## Local setup without Docker

Requirements: Java 21, PostgreSQL, Git and internet access for the first Maven dependency download. The isolated test command also needs Bash and `psql` on PATH.

```sh
git clone https://github.com/MirayBozdogan/cargo-automation-backend.git
cd cargo-automation-backend
```

Create the development database using your PostgreSQL account; the example below uses `postgres`:

```sh
createdb -U postgres cargo_automation_dev
cp .env.local.properties.example .env.local.properties
```

Fill in the local file with your own connection values:

```properties
DB_URL=jdbc:postgresql://localhost:5432/cargo_automation_dev
DB_USERNAME=postgres
DB_PASSWORD=your-local-database-password
JWT_SECRET=your-generated-base64-key
```

Generate a JWT key locally with `openssl rand -base64 32` and put the output in `JWT_SECRET`. Keep `.env.local.properties` out of Git. Run the backend from the repository root so the local file is found.

```sh
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

On Windows use `mvnw.cmd` instead of `./mvnw` and `copy` instead of `cp`.

Password reset and email verification emails go to SMTP `localhost:1025`. To read them locally, start a Mailpit container and open `http://localhost:8025` (this does not need a `.env` file; `docker stop cargo-mailpit` stops it):

```sh
docker run -d --rm --name cargo-mailpit -p 127.0.0.1:1025:1025 -p 127.0.0.1:8025:8025 axllent/mailpit:v1.27
```

If no mail server is running, registration and reset requests still answer normally and the backend logs a warning; the link cannot be delivered.

API base URL: `http://localhost:8080`. Flyway creates the tables from `src/main/resources/db/migration`; Hibernate only validates the schema (`ddl-auto=validate`). The `dev` profile also loads 81 Turkish provinces and 973 districts, plus 7 fictional price ranges, from `src/main/resources/db/dev`. This seed only runs against a database named `cargo_automation_dev`; restarting does not duplicate those sample rows. No account is created by default.

A database created by an earlier version (Hibernate `ddl-auto=update`, no Flyway history) is marked as version 1 on first start and its rows are kept. See the [migration notes](src/main/resources/db/manual/README.md), including how to add the next schema change. Older shipments whose creation time was missing receive the migration time, not a reconstructed historical time.

## First local admin

The development initializer is opt-in and only runs with the `dev` profile on `cargo_automation_dev`. Add these keys to your ignored local properties file and fill in your own email and password:

```properties
DEV_ADMIN_ENABLED=true
DEV_ADMIN_EMAIL=
DEV_ADMIN_PASSWORD=
```

The password must be at least 12 characters and at most 72 UTF-8 bytes. Start the backend; the log shows `Yerel yönetici oluşturuldu`. The initializer hashes the password and creates an `ADMIN`; it never promotes an existing customer, resets an existing admin password or reactivates an existing account, so the setting can stay enabled on later starts. Use a different email if it is already registered under another role. With Docker, the same three keys are read from `.env`.

An admin can create `STAFF` accounts through Personel Yönetimi. Additional admin creation is not exposed in the application UI. This initializer is for local development.

## Shipment lifecycle

```mermaid
stateDiagram-v2
    [*] --> CREATED: customer or staff creates
    CREATED --> ACCEPTED: accept (staff/admin)
    ACCEPTED --> READY_FOR_DISTRIBUTION: prepare (staff/admin)
    READY_FOR_DISTRIBUTION --> OUT_FOR_DELIVERY: assign courier (active staff)
    OUT_FOR_DELIVERY --> DELIVERED: deliver (assigned courier or admin)
    CREATED --> Deleted: sender soft-deletes
    DELIVERED --> [*]
    Deleted --> [*]
```

- A shipment starts as `CREATED` with a server-generated 12-character barcode and creation time.
- Only the sender can soft-delete it, and only while it is `CREATED`. Shipments cannot be edited.
- Acceptance and preparation require staff/admin access and must follow the sequence.
- Courier assignment moves a ready shipment to `OUT_FOR_DELIVERY` in the same transaction.
- Delivery stores `deliveredAt` once. Repeated or out-of-order actions return `409`.
- Customers can read shipments where they are the sender or receiver; knowing a barcode alone does not grant access.

Price calculation uses `width × length × height / 3000`, rounded to two decimals with HALF_UP, then takes the larger of desi and weight. Tariff lower bounds are inclusive and upper bounds exclusive: `[minDesi, maxDesi)`. Price is recalculated on the server when a shipment is saved. Sample prices are fictional.

## Main API routes

`POST /auth/login` sets the JWT in an `HttpOnly` cookie named `cargo_session` (`SameSite=Strict`, 24 hours) and does not return the token in the response body, so browser JavaScript cannot read it. `POST /auth/logout` expires the cookie. An `Authorization: Bearer <token>` header is still accepted for API tools. Accounts and roles are rechecked from the database on each request; deactivation rejects an existing token too. Logout is stateless: a token copied before logout stays valid until it expires; `POST /users/me/logout-all` ends all of them. Changing the password raises the account's token version (`users.token_version`, carried in the token as `ver`), so every token issued before the change is rejected. The token subject is the user id, not the email, so a token never follows an address that moves to another account.

| Method | Route | Access / purpose |
| --- | --- | --- |
| POST | `/auth/register`, `/auth/login`, `/auth/logout` | Public registration (emails a verification link), login (sets session cookie) and logout |
| POST | `/users/me/logout-all` | Authenticated. Ends every session of the account, including this one (raises `token_version` and expires the cookie) |
| POST | `/auth/verify-email` | Public. Marks the account's email as verified with the link's token |
| POST | `/auth/resend-verification` | Public. Emails a new verification link if an unverified active account has this address; the response is the same either way |
| POST | `/auth/forgot-password` | Public. Emails a one-time reset link if an active account has this address; the response is the same either way |
| POST | `/auth/reset-password` | Public. Sets a new password with the link's token and ends the account's sessions |
| GET | `/users/me` | Current authenticated account |
| PUT | `/users/me/password` | Change own password; requires the current password. Ends the account's other sessions and sets a new session cookie for this one |
| GET, POST | `/users/{id}/address` | Read permitted addresses / add own address |
| GET | `/users`, `/users/customers/{id}` | Staff/admin customer list and detail |
| GET, POST | `/staff` | Admin staff list and creation |
| PUT | `/staff/{id}` | Admin staff update |
| PATCH | `/staff/{id}/active` | Admin activation/deactivation |
| GET | `/city`, `/district`, `/price` | Public reference data |
| POST | `/shipment/calculate-price` | Public price preview |
| GET, POST | `/shipment` | Own shipments / create shipment |
| DELETE | `/shipment/{id}` | Soft-delete own shipment as sender |
| GET | `/shipment/tracking/{barcode}` | Safe tracking response for sender/receiver |
| GET | `/shipment/operations` | Staff/admin list, status filter and pagination |
| GET | `/shipment/operations/{id}` | Staff/admin operation detail |
| GET | `/shipment/couriers` | Staff/admin active courier options |
| PATCH | `/shipment/{id}/accept`, `/shipment/{id}/prepare` | Staff/admin ordered transitions |
| PATCH | `/shipment/{id}/assign-courier` | Staff/admin; body contains `courierId` |
| PATCH | `/shipment/{id}/deliver` | Assigned staff/admin delivery |
| GET | `/reports/shipments` | Admin totals and counts for all five statuses |

Reports exclude soft-deleted shipments and include zero counts for empty statuses. Shipment responses contain snapshot names/addresses and small participant/courier DTOs instead of full account objects. OpenAPI/Swagger routes (`/swagger-ui.html`, `/v3/api-docs`) are only open to admins.

Errors return `{"message": "..."}`. Unexpected errors return a general message; the details are only written to the server log.

## Tests and packaging

```sh
bash scripts/test-isolated.sh
```

GitHub Actions runs the same command on every push to `main` and on pull requests, with a temporary PostgreSQL container.

The command creates a temporary PostgreSQL schema, runs `./mvnw clean verify` and removes the schema on exit. It requires a database name ending in `_dev` or `_test`; tests should not be run directly against populated application tables. See [TESTING.md](TESTING.md) for the connection format and details.

The packaged application is `target/staj1-0.0.1-SNAPSHOT.jar`. It can be started from the repo root with:

```sh
java -jar target/staj1-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

## Configuration and local integration

| Variable | Default | Purpose |
| --- | --- | --- |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | Comma-separated frontend origins allowed to call the API with the session cookie. `*` is rejected. |
| `AUTH_COOKIE_SECURE` | `false` | Set to `true` when the API is served over HTTPS. |
| `AUTH_COOKIE_SAME_SITE` | `Strict` | `Strict` or `Lax`. `None` is not supported because it would require CSRF tokens. |
| `FORWARD_HEADERS_STRATEGY` | `none` | Set to `native` only behind a trusted reverse proxy, so rate limits see the real client address. |
| `MAIL_HOST`, `MAIL_PORT` | `localhost`, `1025` | SMTP server for password reset and verification emails (Mailpit locally). `MAIL_USERNAME` / `MAIL_PASSWORD` are optional. |
| `MAIL_FROM` | `no-reply@cargo-automation.local` | Sender address of password reset and verification emails. |
| `PASSWORD_RESET_URL` | `http://localhost:3000/reset-password` | Frontend page the emailed link opens; `?token=...` is appended. |
| `EMAIL_VERIFICATION_URL` | `http://localhost:3000/verify-email` | Frontend page the verification link opens; `?token=...` is appended. |

Password reset links are valid for 30 minutes and only once; only a SHA-256 hash of the link token is stored. Requesting a new link closes earlier unused links, and an account receives at most one link per minute. A completed reset ends every open session of the account and also marks its email as verified.

Login attempts are limited: after 5 wrong passwords for one account from one IP address, or 50 from one address across all accounts, login answers `429` with a `Retry-After` header until the 15-minute window ends. Registration, password reset and verification emails share a limit of 20 requests per address in 15 minutes. The counters are kept in memory, so they reset on restart and are not shared between instances. New passwords need at least 8 characters. A wrong password gives the same answer whether or not the account exists or is inactive.

Emails are case-insensitive: they are trimmed and stored in lower case, and the database rejects any other form. Customers who register themselves must verify their email before they can log in; login with the right password then answers `403` with `"code": "EMAIL_NOT_VERIFIED"`. Verification links are valid for 24 hours and only once, are stored as SHA-256 hashes and only verify the address they were sent to. Changing the email on the profile does not change the login address right away: the new address waits in `users.pending_email` and gets a verification link. Login keeps working with the current address, so a mistyped address cannot lock the account; saving the form again replaces the pending address and closes the earlier link. Opening the link moves the address over and ends the account's sessions (sign in with the new address). If the address was registered by another account in the meantime, the link is refused and the current address stays. Accounts created before migration V4, staff and admins are treated as verified.

The frontend reads the API address from `NEXT_PUBLIC_API_URL` (default `http://localhost:8080`). When either address changes, update both sides. Because the cookie is `SameSite`, the frontend and API must be on the same site (for example `app.example.com` and `api.example.com`, or two ports on `localhost`).

## Scope

This first version covers registration → creation → acceptance → preparation → courier assignment → delivery → tracking. Branch transfers, returns, redelivery, failed-delivery workflows, payments, SMS and maps are outside the first version.

## Author

Miray Bozdoğan · Computer Engineering Student

[GitHub](https://github.com/MirayBozdogan) · [LinkedIn](https://www.linkedin.com/in/miraybozdoğan)
