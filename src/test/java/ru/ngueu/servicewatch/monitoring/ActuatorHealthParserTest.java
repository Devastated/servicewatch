package ru.ngueu.servicewatch.monitoring;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.HealthStatus;

import static org.assertj.core.api.Assertions.assertThat;

class ActuatorHealthParserTest {

    private final ActuatorHealthParser parser = new ActuatorHealthParser(new ObjectMapper());

    @Test
    void parsesUpStatus() {
        HealthParseResult result = parser.parse("{\"status\":\"UP\"}");
        assertThat(result.status()).isEqualTo(HealthStatus.UP);
        assertThat(result.failureType()).isEqualTo(FailureType.NONE);
    }

    @Test
    void parsesDownStatus() {
        HealthParseResult result = parser.parse("{\"status\":\"DOWN\"}");
        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.STATUS_DOWN);
    }

    @Test
    void parsesOutOfServiceStatus() {
        HealthParseResult result = parser.parse("{\"status\":\"OUT_OF_SERVICE\"}");
        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.STATUS_OUT_OF_SERVICE);
    }

    @Test
    void parsesUnknownStatus() {
        HealthParseResult result = parser.parse("{\"status\":\"UNKNOWN\"}");
        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.STATUS_UNKNOWN);
    }

    @Test
    void rejectsInvalidJson() {
        HealthParseResult result = parser.parse("<html>error</html>");
        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.INVALID_RESPONSE);
    }

    @Test
    void rejectsMissingStatusField() {
        HealthParseResult result = parser.parse("{\"components\":{}}");
        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.INVALID_RESPONSE);
    }

    @Test
    void rejectsEmptyBody() {
        HealthParseResult result = parser.parse("   ");
        assertThat(result.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(result.failureType()).isEqualTo(FailureType.INVALID_RESPONSE);
    }
}
