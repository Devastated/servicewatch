package ru.ngueu.servicewatch.monitoring;

import org.springframework.stereotype.Component;
import ru.ngueu.servicewatch.config.MonitoringProperties;
import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.HealthStatus;
import ru.ngueu.servicewatch.domain.MonitoredService;

import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Performs a single health probe and classifies transport, HTTP and payload errors.
 * This makes different kinds of unavailability visible in the statistics instead of
 * reducing everything to a boolean result.
 */
@Component
public class HealthProbeClient {

    private final ActuatorHealthParser healthParser;
    private final MonitoringProperties properties;
    private final HttpClient httpClient;

    public HealthProbeClient(ActuatorHealthParser healthParser, MonitoringProperties properties) {
        this.healthParser = healthParser;
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(Math.max(100, properties.getConnectTimeoutMs())))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public ProbeResult probe(MonitoredService service) {
        URI uri;
        try {
            uri = URI.create(service.getHealthUrl());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null) {
                return failure(FailureType.INVALID_URL, "URL должен быть абсолютным http(s)-адресом", null, 0);
            }
        } catch (IllegalArgumentException ex) {
            return failure(FailureType.INVALID_URL, "Некорректный URL: " + ex.getMessage(), null, 0);
        }

        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(Math.max(100, service.getTimeoutMillis())))
                .header("Accept", "application/json")
                .header("User-Agent", "ServiceWatch/1.0")
                .GET()
                .build();

        long started = System.nanoTime();
        try {
            HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());
            long elapsedMs = elapsedMillis(started);
            String body = readBody(response.body());
            int code = response.statusCode();

            if (code >= 200 && code < 300) {
                HealthParseResult parsed = healthParser.parse(body);
                return new ProbeResult(parsed.status(), code, elapsedMs, parsed.failureType(),
                        parsed.message(), truncate(body, 4000));
            }
            return new ProbeResult(HealthStatus.DOWN, code, elapsedMs, FailureType.HTTP_ERROR,
                    "Health-эндпоинт вернул HTTP " + code, truncate(body, 4000));
        } catch (HttpTimeoutException ex) {
            return failure(FailureType.TIMEOUT,
                    "Превышен таймаут " + service.getTimeoutMillis() + " мс", null, elapsedMillis(started));
        } catch (ConnectException ex) {
            String detail = ex.getMessage() == null || ex.getMessage().isBlank()
                    ? "соединение не установлено" : ex.getMessage();
            FailureType type = detail.toLowerCase().contains("refused")
                    ? FailureType.CONNECTION_REFUSED : FailureType.CONNECTION_ERROR;
            return failure(type, "Ошибка соединения: " + detail, null, elapsedMillis(started));
        } catch (UnknownHostException ex) {
            String detail = ex.getMessage() == null || ex.getMessage().isBlank()
                    ? "имя хоста не разрешено" : ex.getMessage();
            return failure(FailureType.DNS_ERROR, "Не удалось разрешить имя хоста: " + detail,
                    null, elapsedMillis(started));
        } catch (IOException ex) {
            return failure(FailureType.NETWORK_ERROR, "Сетевая ошибка: " + ex.getMessage(),
                    null, elapsedMillis(started));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return failure(FailureType.INTERRUPTED, "Проверка была прервана", null, elapsedMillis(started));
        } catch (RuntimeException ex) {
            return failure(FailureType.INTERNAL_ERROR, "Внутренняя ошибка проверки: " + ex.getMessage(),
                    null, elapsedMillis(started));
        }
    }

    private String readBody(InputStream stream) throws IOException {
        try (InputStream in = stream) {
            byte[] bytes = in.readNBytes(properties.getMaxResponseBytes());
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    private ProbeResult failure(FailureType type, String message, Integer httpStatus, long elapsedMs) {
        return new ProbeResult(HealthStatus.DOWN, httpStatus, elapsedMs, type, message, null);
    }

    private long elapsedMillis(long startedNanos) {
        return Math.max(0, (System.nanoTime() - startedNanos) / 1_000_000);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
