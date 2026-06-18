package ru.ngueu.servicewatch.monitoring;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.HealthStatus;

import java.io.IOException;

/**
 * Parses a Spring Boot Actuator health response of the form {"status":"UP"}.
 * The root status field is used, exactly as described in the Actuator health API.
 */
@Component
public class ActuatorHealthParser {

    private final ObjectMapper objectMapper;

    public ActuatorHealthParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public HealthParseResult parse(String body) {
        if (body == null || body.isBlank()) {
            return new HealthParseResult(HealthStatus.DOWN, FailureType.INVALID_RESPONSE,
                    "Пустой ответ health-эндпоинта");
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root == null || !root.isObject()) {
                return new HealthParseResult(HealthStatus.DOWN, FailureType.INVALID_RESPONSE,
                        "Ответ не является JSON-объектом");
            }
            JsonNode statusNode = root.get("status");
            if (statusNode == null || !statusNode.isTextual() || statusNode.asText().isBlank()) {
                return new HealthParseResult(HealthStatus.DOWN, FailureType.INVALID_RESPONSE,
                        "В JSON-ответе отсутствует поле status");
            }
            String status = statusNode.asText().trim().toUpperCase();
            return switch (status) {
                case "UP" -> new HealthParseResult(HealthStatus.UP, FailureType.NONE, "Сервис доступен");
                case "DOWN" -> new HealthParseResult(HealthStatus.DOWN, FailureType.STATUS_DOWN,
                        "Сервис сообщил статус DOWN");
                case "OUT_OF_SERVICE" -> new HealthParseResult(HealthStatus.DOWN, FailureType.STATUS_OUT_OF_SERVICE,
                        "Сервис выведен из эксплуатации (OUT_OF_SERVICE)");
                case "UNKNOWN" -> new HealthParseResult(HealthStatus.DOWN, FailureType.STATUS_UNKNOWN,
                        "Сервис сообщил неопределённый статус UNKNOWN");
                default -> new HealthParseResult(HealthStatus.DOWN, FailureType.INVALID_STATUS,
                        "Неизвестное значение status: " + status);
            };
        } catch (IOException ex) {
            return new HealthParseResult(HealthStatus.DOWN, FailureType.INVALID_RESPONSE,
                    "Некорректный JSON в ответе health-эндпоинта");
        }
    }
}
