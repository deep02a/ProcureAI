package com.procureai.gateway;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutesTest {
    private static HttpServer auth;
    private static HttpServer procurement;
    @LocalServerPort int port;

    private static HttpServer upstream(String name, int status) throws IOException {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            try (exchange) {
                byte[] body = (name + exchange.getRequestURI()).getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        return server;
    }

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry registry) throws IOException {
        auth = upstream("auth", 200);
        procurement = upstream("procurement", 503);
        registry.add("AUTH_SERVICE_URL", () -> "http://127.0.0.1:" + auth.getAddress().getPort());
        registry.add("PROCUREMENT_SERVICE_URL", () -> "http://127.0.0.1:" + procurement.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        auth.stop(0);
        procurement.stop(0);
    }

    private HttpResponse<String> request(String method, String path) throws Exception {
        var uri = URI.create("http://127.0.0.1:" + port + "/api/v1/" + path);
        var request = HttpRequest.newBuilder(uri).method(method, HttpRequest.BodyPublishers.noBody()).build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    @Test
    void preservesAuthPathAndQuery() throws Exception {
        var response = request("GET", "auth/health?probe=1");
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("auth/api/v1/auth/health?probe=1");
    }

    @Test
    void passesThroughProcurementFailure() throws Exception {
        var response = request("GET", "procurement/health");
        assertThat(response.statusCode()).isEqualTo(503);
        assertThat(response.body()).isEqualTo("procurement/api/v1/procurement/health");
    }

    @Test
    void exposesOnlyTheIntendedRegistrationMethods() throws Exception {
        assertThat(request("GET", "auth/csrf").body()).isEqualTo("auth/api/v1/auth/csrf");
        assertThat(request("POST", "auth/register").body()).isEqualTo("auth/api/v1/auth/register");
        assertThat(request("POST", "auth/csrf").statusCode()).isEqualTo(404);
        assertThat(request("GET", "auth/register").statusCode()).isEqualTo(404);
    }

    @Test
    void excludesOtherPaths() throws Exception {
        assertThat(request("GET", "auth/users").statusCode()).isEqualTo(404);
    }

    @Test
    void excludesHealthPost() throws Exception {
        assertThat(request("POST", "auth/health").statusCode()).isEqualTo(404);
    }
}
