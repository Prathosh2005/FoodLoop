# FoodLoop – Smart Food Rescue & Redistribution Platform

FoodLoop is a web-based food rescue and redistribution platform designed to reduce food waste and address food insecurity by connecting food donors with verified NGOs and charitable organizations.

Restaurants, hotels, caterers, event organizers, and other food providers can list their surplus food, including quantity, food category, preparation time, location, and collection deadline. Verified NGOs can discover nearby donations, request available food, and coordinate pickups efficiently.

The platform streamlines the entire food donation lifecycle — from listing surplus food and managing donation requests to pickup coordination and QR-based collection verification.

FoodLoop aims to make food redistribution more transparent, efficient, and accessible while promoting sustainability and reducing unnecessary food waste.

### Key Objectives
- Reduce food waste through organized surplus food redistribution.
- Connect food providers with verified NGOs and charitable organizations.
- Enable location-based discovery of nearby food donations.
- Simplify donation requests and pickup coordination.
- Verify food collection through QR-based verification.
- Track food rescued and its social and environmental impact.
- Provide a secure, role-based platform for participating organizations.

### Technology Stack

| Category | Technology |
|---|---|
| Backend | Java 21 |
| Backend Framework | Spring Boot |
| API | REST APIs |
| Security | Spring Security, JWT Authentication |
| Password Encryption | BCrypt |
| ORM | Spring Data JPA, Hibernate |
| Database | PostgreSQL |
| Frontend | React, TypeScript |
| Styling | Tailwind CSS |
| Maps | Leaflet, OpenStreetMap |
| Charts & Analytics | Recharts |
| QR Code | ZXing |
| Build Tool | Maven |
| Testing | JUnit 5, Mockito |
| API Documentation | Swagger / OpenAPI |
| Version Control | Git, GitHub |
| Development Tool | Antigravity |

### Architecture
FoodLoop follows a modular monolithic architecture with separate frontend and backend applications, REST API communication, role-based access control, and a relational database.

### Module 6: QR-Based Collection Verification

#### Workflow
1. A verified NGO schedules a pickup for an `APPROVED` donation request (`SCHEDULED`).
2. The owning verified provider confirms the pickup (`CONFIRMED`).
3. An authorised user of the NGO starts the pickup upon arrival (`IN_PROGRESS`).
4. The provider generates a single-use, 256-bit cryptographically random QR verification token (`POST /api/provider/pickups/{pickupId}/verification-qr`), receiving the raw token once to display at the collection site; only a SHA-256 hash is stored in PostgreSQL. Regenerating a token invalidates any previous unconsumed token.
5. An authorised user of the same verified NGO scans the QR code and submits the token (`POST /api/ngo/pickups/verify-collection`).
6. The backend validates the token hash (in constant time), expiry, and ownership under canonical pessimistic locking (`FoodDonation -> DonationRequest -> Pickup -> PickupVerificationToken`), atomically marks the token `CONSUMED`, transitions the pickup to `COMPLETED` with `actualCollectedAt`, and creates a permanent `CollectionVerification` audit record.

#### Collection Verification Endpoints

| Method | Endpoint | Actor | Purpose |
|---|---|---|---|
| `POST` | `/api/provider/pickups/{pickupId}/verification-qr` | Verified `PROVIDER` | Generate/regenerate a one-time QR verification token for an `IN_PROGRESS` pickup |
| `POST` | `/api/ngo/pickups/verify-collection` | Verified `NGO` | Verify a scanned QR token, complete the pickup (`COMPLETED`), and record `CollectionVerification` |

Configuration property (safe default `30` minutes, no secrets stored in properties):
- `foodloop.pickup.qr-token.expiration-minutes=${FOODLOOP_QR_TOKEN_EXPIRATION_MINUTES:30}`

---

## Backend Production Deployment & Database Migration Guide

### 1. Runtime Prerequisites
- **Java:** JDK 21 (LTS)
- **PostgreSQL:** PostgreSQL 15+ (verified on PostgreSQL 19)
- **Build tool:** Maven Wrapper (`foodloop-backend/mvnw.cmd` on Windows, `./mvnw` on Linux/macOS)

### 2. Required Environment Variables
See `foodloop-backend/.env.example` for a template. Production (`SPRING_PROFILES_ACTIVE=prod`) fails fast at startup if required variables are omitted (there are no hardcoded credentials, localhost DB fallbacks, or wildcard CORS defaults in production).

| Variable | Required in `prod` | Description |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | Recommended (`prod`) | Spring profile: `dev` for local development (allows `foodloop_db` localhost default via `DB_URL`), `prod` for strict production validation. |
| `DB_URL` | **Yes** | PostgreSQL JDBC URL (for example `jdbc:postgresql://db.internal:5432/foodloop_prod`). |
| `DB_USERNAME` | **Yes** | Least-privilege PostgreSQL role/username used by FoodLoop. |
| `DB_PASSWORD` | **Yes** | Password for `DB_USERNAME`. Never commit real passwords or `.env` files. |
| `FOODLOOP_JWT_SECRET` | **Yes** | High-entropy random HMAC signing secret (minimum 256 bits / 32+ bytes). |
| `FOODLOOP_JWT_EXPIRATION_MS` | Optional (default `86400000`) | JWT access token lifetime in milliseconds. |
| `FOODLOOP_QR_TOKEN_EXPIRATION_MINUTES` | Optional (default `30`) | One-time QR pickup token validity duration in minutes. |
| `FOODLOOP_CORS_ALLOWED_ORIGINS` | **Yes** | Comma-separated explicit frontend origin(s), e.g. `https://app.foodloop.org`. Wildcards (`*`) are rejected at startup. |
| `SERVER_PORT` | Optional (default `8080`) | HTTP listen port bound by Spring Boot. |

### 3. Spring Profiles & Hibernate Settings
- Base (`application.properties`) and production (`application-prod.properties`) enforce:
  - `spring.jpa.hibernate.ddl-auto=validate`
  - `spring.jpa.open-in-view=false`
  - `spring.jpa.show-sql=false`
  - `spring.flyway.enabled=true`, `spring.flyway.baseline-on-migrate=false`, `spring.flyway.validate-on-migrate=true`
- Local development uses `SPRING_PROFILES_ACTIVE=dev` (`start-foodloop.ps1` sets `dev` automatically if unset).

### 4. Database Initialization & Migrations (Flyway)

#### Fresh Empty Database
1. Create an empty target PostgreSQL database (for example `foodloop_prod`) and grant privileges to `DB_USERNAME`.
2. Start the backend with `SPRING_PROFILES_ACTIVE=prod`.
3. Flyway automatically executes:
   - `V1__baseline_schema.sql`: creates all 8 domain/audit tables, primary keys, foreign keys (without cascade deletes), unique constraints, and indexes.
   - `V2__add_active_workflow_partial_unique_indexes.sql`: adds PostgreSQL partial unique indexes (`uk_donation_requests_active_ngo` and `uk_pickups_active_request`) enforcing active-workflow uniqueness at the database level.
4. Hibernate then validates every JPA entity against the migrated PostgreSQL schema (`ddl-auto=validate`).

#### Adopting Flyway on an Existing Pre-Flyway Database (Manual Baseline Procedure)
Production keeps `spring.flyway.baseline-on-migrate=false` intentionally so Flyway never silently marks an unknown or drifted schema as valid. To adopt Flyway on an existing database previously created without Flyway:
1. **Back up the database first** (`pg_dump -Fc ...`).
2. Verify the existing schema matches `V1__baseline_schema.sql` (and does not contain duplicate active `donation_requests` or active `pickups` that would violate `V2`).
3. Run Flyway baseline once manually at version `1` against that target database:
   - Using Maven Flyway plugin or Flyway CLI: set `-Dflyway.baselineVersion=1` and execute `baseline` against `DB_URL` / `DB_USERNAME` / `DB_PASSWORD`.
4. Start the application normally with `baseline-on-migrate=false`; Flyway detects version `1` in `flyway_schema_history` and applies `V2__add_active_workflow_partial_unique_indexes.sql`.

#### Migration Safety, Backups, and Rollback Limitations
- **Always take a verified PostgreSQL backup before deploying a new release with schema migrations.**
- FoodLoop uses forward-only SQL migrations (`V1`, `V2`, ...); Flyway Community does not perform automated `UNDO` migrations. Never edit an already-applied `V*` migration file (Flyway `validate-on-migrate=true` rejects checksum mismatches). To revert a failed schema change in production, restore from the pre-migration backup or publish a new forward-fix `V<N>` migration.

### 5. Health & Readiness Endpoints
Only minimal status probes are publicly accessible; diagnostic Actuator endpoints (`/actuator/env`, `/actuator/beans`, `/actuator/configprops`, etc.) are unexposed and protected behind `PLATFORM_ADMIN` authorization, and health details/components are disabled (`show-details=never`, `show-components=never`).

| Endpoint | Purpose | Healthy (`DB up`) | Degraded (`DB unreachable`) |
|---|---|---|---|
| `GET /api/health` | Application + PostgreSQL `SELECT 1` probe | `200 OK` (`{"success":true,"data":{"status":"UP"}}`) | `503 Service Unavailable` (`{"success":false,"message":"Service unavailable"}`) |
| `GET /actuator/health` | Aggregate Actuator health status | `200 OK` (`{"status":"UP"}`) | `503 Service Unavailable` (`{"status":"DOWN"}`) |
| `GET /actuator/health/liveness` | Container liveness probe (`livenessState`) | `200 OK` (`{"status":"UP"}`) | `200 OK` while JVM process is alive |
| `GET /actuator/health/readiness` | Traffic readiness probe (`readinessState,db`) | `200 OK` (`{"status":"UP"}`) | `503 Service Unavailable` |

### 6. Security, HTTPS/TLS & Admin Bootstrap
- **HTTPS / TLS:** Terminate TLS 1.2+ at a reverse proxy or load balancer (Nginx, Caddy, cloud ingress) in front of Spring Boot (`SERVER_PORT`) and serve only HTTPS origins in `FOODLOOP_CORS_ALLOWED_ORIGINS`.
- **Platform Admin Bootstrap:** Public `/api/auth/register` only registers `PROVIDER` and `NGO` organisation users (`PENDING` verification). There is no public `PLATFORM_ADMIN` registration endpoint; provision the initial `PLATFORM_ADMIN` account cleanly via an out-of-band SQL seed or controlled operator script after `V1` creates the `users` table.

### 7. Verification Commands (Test DB Isolation)
- Fast unit & WebMvc test suite (uses mocked `DataSource`, never touches PostgreSQL):
  - `.\mvnw.cmd test`
- Real PostgreSQL & Flyway integration suite (opt-in, strictly targets `foodloop_test_db` and never `foodloop_db`):
  - `.\mvnw.cmd "-Dfoodloop.postgres.integration=true" clean verify`
