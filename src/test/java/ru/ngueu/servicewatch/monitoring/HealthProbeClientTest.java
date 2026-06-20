package ru.ngueu.servicewatch.monitoring;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import ru.ngueu.servicewatch.config.MonitoringProperties;
import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.HealthStatus;
import ru.ngueu.servicewatch.domain.MonitoredService;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class HealthProbeClientTest {

    private HttpServer server;
    private final HealthProbeClient client = new HealthProbeClient(
            new ActuatorHealthParser(new ObjectMapper()), new MonitoringProperties());

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void returnsUpForHealthyActuatorResponse() throws IOException {
        int port = startServer("/health", 200, "{\"status\":\"UP\"}", 0);
        ProbeResult result = client.probe(service(port, 1000));

        assertThat(result.status()).isEqualTo(HealthStatus.UP);
        assertThat(result.httpStatus()).isEqualTo(200);
        assertThat(result.failureType()).isEqualTo(FailureType.NONE);
    }

    @Test
    void returnsDownForActuatorDownResponse() throws IOException {
        int port = startServer("/health", 200, "{\"status\":\"DOWN\"}", 0);
        ProbeResult result = client.probe(service(port, 1000));

        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.STATUS_DOWN);
    }

    @Test
    void returnsDownForHttpError() throws IOException {
        int port = startServer("/health", 503, "{\"status\":\"DOWN\"}", 0);
        ProbeResult result = client.probe(service(port, 1000));

        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.httpStatus()).isEqualTo(503);
        assertThat(result.failureType()).isEqualTo(FailureType.HTTP_ERROR);
    }

    @Test
    void returnsDownForInvalidPayload() throws IOException {
        int port = startServer("/health", 200, "not a json", 0);
        ProbeResult result = client.probe(service(port, 1000));

        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.INVALID_RESPONSE);
    }

    @Test
    void classifiesTimeout() throws IOException {
        int port = startServer("/health", 200, "{\"status\":\"UP\"}", 500);
        ProbeResult result = client.probe(service(port, 100));

        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.TIMEOUT);
    }

    @Test
    void classifiesConnectionRefused() throws IOException {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        ProbeResult result = client.probe(service(port, 1000));

        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isIn(FailureType.CONNECTION_REFUSED, FailureType.CONNECTION_ERROR);
    }

    @Test
    void rejectsInvalidUrl() {
        MonitoredService service = new MonitoredService("bad", null, "ftp://example.com/health", 1000, true);
        ProbeResult result = client.probe(service);

        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.INVALID_URL);
    }

    private int startServer(String path, int status, String body, long delayMs) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(path, exchange -> {
            try {
                if (delayMs > 0) {
                    Thread.sleep(delayMs);
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream output = exchange.getResponseBody()) {
                    output.write(bytes);
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        server.start();
        return server.getAddress().getPort();
    }

    private MonitoredService service(int port, int timeout) {
        return new MonitoredService("test", null,
                "http://127.0.0.1:" + port + "/health", timeout, true);
    }
}
