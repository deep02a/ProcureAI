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
