# Day 5 · One entry point for two services

Run these commands from the repository root in Windows PowerShell with JDK 21.
The existing Maven wrapper selects each independent project via -f.
In IntelliJ, add both new pom.xml files as Maven projects.

## Build and test without Docker

```powershell
.\backend\auth-service\mvnw.cmd -f backend\procurement-service\pom.xml clean verify
.\backend\auth-service\mvnw.cmd -f backend\api-gateway\pom.xml clean verify
```

Expect one MVC test and four gateway tests. The gateway tests start two local HTTP servers on random ports. One intentionally returns 503 so we can verify that clients see downstream errors.

## Run locally

Use separate terminals for the two commands. The heap caps help on an 8 GB laptop. Each JVM also uses memory outside the heap.

```powershell
java -Xmx192m -jar backend\procurement-service\target\procurement-service-0.0.1-SNAPSHOT.jar
java -Xmx192m -jar backend\api-gateway\target\api-gateway-0.0.1-SNAPSHOT.jar
```

First try Procurement without Docker. For Auth follow the [Day 4 startup guide](../auth-service/README.md) in a separate terminal with PostgreSQL running. Keep database credentials in the Auth terminal only.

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
