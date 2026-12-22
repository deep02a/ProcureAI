# ProcureAI Auth Service · Day 3

This first exercise checks whether the Spring web application can answer HTTP requests. Login, tokens, database connectivity and dependency readiness checks come later.

## Run locally

Install JDK 21. Check that both `java -version` and `javac -version` show 21. Open this directory in your terminal or open pom.xml as a Maven project in IntelliJ. The Maven Wrapper downloads Maven and the dependencies on first use.

| Task | Windows PowerShell | macOS or Linux |
| --- | --- | --- |
| Verify Maven and JDK | `.\mvnw.cmd -v` | `./mvnw -v` |
| Test and package | `.\mvnw.cmd clean verify` | `./mvnw clean verify` |
| Run | `.\mvnw.cmd spring-boot:run` | `./mvnw spring-boot:run` |

If ZIP extraction removed execute permissions, run `chmod +x mvnw` on macOS or Linux. Stop the server with Ctrl+C.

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
