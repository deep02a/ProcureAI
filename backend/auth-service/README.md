# ProcureAI Auth Service · Day 4

PostgreSQL now starts alongside Auth in local development. Flyway applies the Auth migrations at application startup. Hibernate validates the two mapped entities. The health endpoint still checks HTTP liveness only. Login and token issuance come later.

## Start on Windows

Start Docker Desktop. In PowerShell at the repository root, choose a private local database password when prompted. Save it in your password manager. Use the same password in every new session because the volume retains the initial credentials.

```powershell
$env:AUTH_DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Local DB password' -AsSecureString)).Password
docker compose -f infra/docker-compose.yml up -d --wait
cd backend/auth-service
.\mvnw.cmd -v
$env:AUTH_DB_TEST = 'true'
.\mvnw.cmd clean verify
.\mvnw.cmd spring-boot:run
```

Use JDK 21. In IntelliJ set AUTH_DB_PASSWORD in the run configuration if launching from the IDE. On Linux or macOS export the same variables and use ./mvnw. The default database is auth_db on 127.0.0.1 port 5432. AUTH_DB_URL overrides the JDBC URL. Use a dedicated local database only. The Compose bootstrap user has PostgreSQL superuser privileges and is unsuitable for deployment.

With AUTH_DB_TEST=true expect seven tests. The duplicate email test intentionally triggers a unique constraint error in the logs. Check the Maven summary. With the variable unset only three web and service tests run. Test transactions roll back user data. Migrations persist.

From another terminal in backend/auth-service with AUTH_DB_PASSWORD set, inspect the tables and roles.

```powershell
docker compose -f ../../infra/docker-compose.yml exec postgres psql -U auth_user -d auth_db -c "\dt"
docker compose -f ../../infra/docker-compose.yml exec postgres psql -U auth_user -d auth_db -c "SELECT name FROM roles ORDER BY name"
```

Stop Spring with Ctrl+C and run `docker compose -f ../../infra/docker-compose.yml stop` from the service directory. Avoid down -v unless you intend to erase the volume.

## How migrations work

V1 creates six tables from the Auth section of docs/Database-Schema.sql. V2 seeds four roles. Flyway records applied versions in flyway_schema_history. Add a V3 migration for future changes and update the design reference separately. Do not run the entire design file against auth_db.

## Check the web endpoint

Use Postman or your browser to GET http://localhost:8081/api/v1/auth/health. Alternatively, import [the Postman collection](health.postman_collection.json) and run both requests. No body or credentials are needed. Expect HTTP 200 and JSON.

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
