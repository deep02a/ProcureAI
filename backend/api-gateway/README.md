# ProcureAI Gateway · Health and registration

Run these commands from the repository root in Windows PowerShell with JDK 21.
The existing Maven wrapper selects each independent project via -f.
In IntelliJ, add both new pom.xml files as Maven projects.

## Build and test without Docker

```powershell
.\backend\auth-service\mvnw.cmd -f backend\procurement-service\pom.xml clean verify
.\backend\auth-service\mvnw.cmd -f backend\api-gateway\pom.xml clean verify
```

Expect one Procurement MVC test and five gateway tests. The gateway tests start two local HTTP servers on random ports. One intentionally returns 503 so we can verify that clients see downstream errors.

## Run locally

Use separate terminals for the two commands. The heap caps help on an 8 GB laptop. Each JVM also uses memory outside the heap.

```powershell
java -Xmx192m -jar backend\procurement-service\target\procurement-service-0.0.1-SNAPSHOT.jar
java -Xmx192m -jar backend\api-gateway\target\api-gateway-0.0.1-SNAPSHOT.jar
```

First try Procurement without Docker. For Auth follow the [Auth startup guide](../auth-service/README.md#start-on-windows) in a separate terminal with PostgreSQL running. Keep database credentials in the Auth terminal only.

```powershell
curl.exe -i http://127.0.0.1:8080/api/v1/procurement/health
curl.exe -i http://127.0.0.1:8080/api/v1/auth/health
curl.exe -i -X POST http://127.0.0.1:8080/api/v1/auth/health
curl.exe -i http://127.0.0.1:8080/api/v1/auth/users
```

Expect 200 from both running services, then 404 twice. Direct POST to Auth on 8081 returns 405. The gateway has no matching POST route. The GET routes preserve the path and query. Override AUTH_SERVICE_URL or PROCUREMENT_SERVICE_URL in the gateway terminal before launch to change the upstream origin. Connection timeout is 2 seconds and response timeout is 5 seconds.

If a GET fails, try its path directly on 8081 for Auth or 8082 for Procurement. Check the service logs and gateway configuration. These endpoints prove HTTP liveness only. This local exercise implements neither authentication nor purchase operations. Stop each Java process with Ctrl+C and stop Compose using the Auth guide.

## Day 5 lab in Postman

Import [the collection](day5.postman_collection.json) into Postman Desktop and run it with all three apps started. The collection uses loopback addresses and requires no secrets. If you changed ports, edit the three collection variables. Expect seven requests and 15 passing assertions.

1. Compare each pair of GET requests. Direct and forwarded responses should identify the same service. The gateway preserves the path.
2. Predict what happens when you POST to Auth health. On 8081 Spring MVC recognizes the path and rejects the method (405). On 8080 the GET predicate excludes the request, so no route matches (404).
3. Try the unconfigured users path. A 404 here shows that the gateway does not expose every Auth path.

For a failure experiment, stop only Procurement and send the two gateway GET requests again. Procurement should fail while Auth continues to respond. The 503 in GatewayRoutesTest comes from a running test server. A stopped service cannot send an HTTP response, so the gateway handles the connection failure itself. Restart Procurement before rerunning the full collection.

## Day 6 registration lab

Start [PostgreSQL and Auth](../auth-service/README.md#start-on-windows) in one terminal. In another terminal at the repository root start the gateway with JDK 21.

```powershell
.\backend\auth-service\mvnw.cmd -f backend\api-gateway\pom.xml spring-boot:run
```

Procurement can stay stopped. **Each successful run adds one demo organization and its active admin to your local database.** The lab generates a disposable password. Use only test data. Choose one of the following methods.

### Postman Desktop

Import [the Day 6 collection](day6.postman_collection.json) and run all five requests together in order, with cookies enabled. The first request saves the token for this run. Keep the same host throughout. Expect 11 assertions to pass.

| Request | Expected result |
| --- | --- |
| GET /api/v1/auth/csrf | 200 and a token tied to the session |
| POST without the CSRF header | 403 before controller invocation |
| POST with invalid email | 400 and an email field error |
| POST with an organizationId | 400 and INVALID_BODY |
| POST with valid input | 201 and two string IDs |

### Windows PowerShell

In a third terminal, preserve the cookie with `-SessionVariable` and reuse it with `-WebSession`.

```powershell
$base = 'http://127.0.0.1:8080/api/v1/auth'
$csrf = Invoke-RestMethod -Uri "$base/csrf" -SessionVariable signupSession
$body = @{
    organizationName = 'Day 6 demo'
    name = 'Alex'
    email = 'alex@example.org'
    password = [guid]::NewGuid().ToString('N')
} | ConvertTo-Json
Invoke-RestMethod -Uri "$base/register" -Method Post -WebSession $signupSession `
    -Headers @{'X-CSRF-TOKEN' = $csrf.token} -ContentType 'application/json' -Body $body
```

If you receive 403 after restarting Auth, fetch a fresh token and use the new session. A 201 response creates the account. It does not sign the admin in.
