# ProcureAI Auth Service · Day 7, Lesson 1

PostgreSQL now starts alongside Auth in local development. Flyway applies the Auth migrations at application startup. Hibernate validates the two mapped entities. The health endpoint still checks HTTP liveness only. Credential verification runs inside Auth. The public login endpoint and token issuance come later.

## First administrator

The [registration lab](../api-gateway/README.md#day-6-registration-lab) exercises FR-01 in [the requirements](../../docs/SRS.md). Use fictional data on a local database. Keep the PostgreSQL password separate from account passwords.

1. Get `/api/v1/auth/csrf` via the gateway on `127.0.0.1:8080`. Keep the session cookie and send the returned token in the `X-CSRF-TOKEN` header on `POST /api/v1/auth/register`. The anonymous session supports CSRF checks. Login comes later.
2. `WebSecurityConfiguration` permits signup before login. Spring Security rejects missing or mismatched CSRF credentials with 403 before Spring MVC handles the body. The read-only health path is exempt to preserve its existing method handling.
3. `RegistrationController` binds the JSON to `RegistrationRequest`. Send exactly `organizationName`, `name`, `email` and `password`. Extra fields, malformed JSON or validation failures return 400. Auth rejects unknown JSON properties globally.

## From validated input to PostgreSQL

1. `OrganizationRegistrationService.register` accepts the organization name, admin name, email and password. The caller cannot select an existing organization or supply roles.
2. `PasswordConfiguration` provides Spring Security’s BCrypt encoder with cost 12 for local development. Passwords must be nonblank, at least 15 Unicode code points and at most 72 UTF-8 bytes. The service hashes before opening the write transaction. Benchmark the cost and add abuse controls before public use.
3. `RegistrationStore.create` persists the new organization and active user, flushes both inserts, and assigns the seeded ADMIN role by name. The JPA and JDBC writes share one transaction. An invalid account or missing role rolls back the operation.
4. A 201 response contains only the organization and user IDs as strings. Registering again creates a separate organization, even with the same display name. Role checks on business operations will come later.

## Credential verification

An email can belong to two organizations. The Day 7 service checks one account at a time.
It runs inside Auth and has no HTTP route yet. Registration still creates a fresh organization.

1. [CredentialVerifier.verify](src/main/java/com/procureai/auth/account/CredentialVerifier.java) receives an organization ID, email and candidate password. The caller must keep the exact email used at signup.
2. [UserAccountRepository](src/main/java/com/procureai/auth/account/UserAccountRepository.java) selects by both organization ID and email. On a lookup miss the verifier still runs a BCrypt comparison against a precomputed dummy hash to reduce timing differences.
3. The verifier calls `PasswordEncoder.matches(candidate, storedHash)`. Registration and verification share the 72-byte UTF-8 limit. Only registration sets the minimum length for new passwords.
4. A match on an ACTIVE account returns a `VerifiedAccount` with just the organization ID and user ID. An unknown account, a wrong password and an inactive account all return `Optional.empty()`. Checking credentials grants no permissions by itself.

[CredentialVerifierTest](src/test/java/com/procureai/auth/account/CredentialVerifierTest.java) covers missing accounts, disabled users and invalid inputs. In [OrganizationRegistrationTest](src/test/java/com/procureai/auth/account/OrganizationRegistrationTest.java), two organizations register the same email with different passwords. PostgreSQL and BCrypt verify that each password works only for its own organization.

## Start on Windows

Start Docker Desktop. In PowerShell at the repository root, choose a private local database password when prompted. Save it in your password manager. Use the same password in every new session because the volume retains the initial credentials.

```powershell
$env:AUTH_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Local DB password' -AsSecureString)).Password
docker.exe compose -f infra/docker-compose.yml up -d --wait
cd backend/auth-service
.\mvnw.cmd -v
$env:AUTH_DB_TEST = 'true'
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

Use JDK 21. In IntelliJ set AUTH_DB_PASSWORD in the run configuration if launching from the IDE. On Linux or macOS export the same variables and use ./mvnw. The default database is auth_db on 127.0.0.1 port 5432. AUTH_DB_URL overrides the JDBC URL. Use a dedicated local database only. The Compose bootstrap user has PostgreSQL superuser privileges and is unsuitable for deployment.

With AUTH_DB_TEST=true expect 28 Auth tests. The duplicate email test intentionally triggers a unique constraint error in the logs. Check the Maven summary. With the variable unset the 21 web and unit tests run and seven database tests are skipped. Migrations persist.

Read `RegistrationControllerTest` for session, CSRF, validation and response checks, `OrganizationRegistrationServiceTest` for rejected passwords and `OrganizationRegistrationTest` for the PostgreSQL checks. The success test uses a rollback-only test transaction. The invalid-admin test intentionally has no outer test transaction so it observes whether the store itself rolled back the organization insert.

From another terminal in backend/auth-service with AUTH_DB_PASSWORD set, inspect the tables and roles.

```powershell
docker compose -f ../../infra/docker-compose.yml exec postgres psql -U auth_user -d auth_db -c "\dt"
docker compose -f ../../infra/docker-compose.yml exec postgres psql -U auth_user -d auth_db -c "SELECT name FROM roles ORDER BY name"
```

Stop Spring with Ctrl+C and run `docker compose -f ../../infra/docker-compose.yml stop` from the service directory. Avoid down -v unless you intend to erase the volume.

## How migrations work

V1 creates six tables from the Auth section of docs/Database-Schema.sql. V2 seeds four roles. Flyway records applied versions in flyway_schema_history. Add a V3 migration for future changes and update the design reference separately. Do not run the entire design file against auth_db.

## Check the web endpoint

Use Postman or your browser to GET http://127.0.0.1:8081/api/v1/auth/health. Alternatively, import [the Postman collection](health.postman_collection.json) and run both requests. No body or credentials are needed. Expect HTTP 200 and JSON.

```json
{"service":"auth-service","status":"UP","message":"ProcureAI Auth Service is running"}
```

## Follow the request

1. Maven reads pom.xml. The web starter brings Spring MVC, embedded Tomcat and Jackson. The test starter is only on the test classpath.
2. AuthApplication starts Spring Boot. The application annotation combines configuration, automatic setup and component scanning.
3. Spring injects the name from application.yaml into HealthService and passes that service to HealthController. This is an example of inversion of control.
4. Spring MVC dispatches the GET request to getHealth(). Jackson converts the returned Java record to JSON.
5. HealthControllerTest uses MockMvc to exercise the route without binding a real port. Running the packaged application checks the real HTTP server too.

## Try it

Change server.port to 8085, restart and request the same path on port 8085. Predict whether the MockMvc test will still pass. It should, because it addresses the route without a network port. Restore 8081 afterwards.

## Lesson 9 · Trace a rejected signup

[ApiExceptionHandler](src/main/java/com/procureai/auth/web/ApiExceptionHandler.java) uses `@RestControllerAdvice` to share input error handling across Auth MVC controllers. [RegistrationController](src/main/java/com/procureai/auth/account/RegistrationController.java) handles successful signup. The table assumes a valid CSRF token and session.

| Input | Where processing stops | HTTP 400 code | Field |
| --- | --- | --- | --- |
| Malformed JSON or unknown property | JSON conversion | `INVALID_BODY` | `body` |
| Invalid email or blank name | DTO validation | `VALIDATION_FAILED` | Each invalid field |
| Password outside the policy | Registration service | `VALIDATION_FAILED` | `password` |

The client can use `code` to identify the problem and `errors[].field` to place messages next to form controls. Field order can vary. Never return raw parser exceptions, rejected passwords or stack traces.

Spring Security rejects a missing CSRF token with 403 before MVC. Unsupported request media types keep their 415 response. Unexpected server failures must not be classified as invalid input.

From `backend/auth-service`, run the focused MockMvc tests without PostgreSQL.

```powershell
.\mvnw.cmd "-Dtest=RegistrationControllerTest" test
```
