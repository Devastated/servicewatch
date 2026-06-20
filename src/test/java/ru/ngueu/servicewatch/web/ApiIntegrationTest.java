package ru.ngueu.servicewatch.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import ru.ngueu.servicewatch.domain.AppUser;
import ru.ngueu.servicewatch.domain.FailureType;
import ru.ngueu.servicewatch.domain.Incident;
import ru.ngueu.servicewatch.domain.MonitoredService;
import ru.ngueu.servicewatch.domain.Role;
import ru.ngueu.servicewatch.repository.HealthCheckRepository;
import ru.ngueu.servicewatch.repository.IncidentRepository;
import ru.ngueu.servicewatch.repository.MonitoredServiceRepository;
import ru.ngueu.servicewatch.repository.UserRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private MonitoredServiceRepository serviceRepository;
    @Autowired
    private HealthCheckRepository healthCheckRepository;
    @Autowired
    private IncidentRepository incidentRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        incidentRepository.deleteAll();
        healthCheckRepository.deleteAll();
        serviceRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new AppUser("admin", passwordEncoder.encode("admin123"), Role.ADMIN, true));
        userRepository.save(new AppUser("viewer", passwordEncoder.encode("viewer123"), Role.USER, true));
    }

    @Test
    void loginReturnsJwtToken() throws Exception {
        String token = login("admin", "admin123");
        org.assertj.core.api.Assertions.assertThat(token).isNotBlank();

        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void rejectsWrongPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", "admin", "password", "wrong"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanCreateServiceAndViewerCannot() throws Exception {
        String adminToken = login("admin", "admin123");
        String viewerToken = login("viewer", "viewer123");

        String request = objectMapper.writeValueAsString(Map.of(
                "name", "Payment API",
                "description", "Платёжный сервис",
                "healthUrl", "http://localhost:8080/actuator/health",
                "timeoutMillis", 3000,
                "active", true
        ));

        mockMvc.perform(post("/api/v1/admin/services")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").exists())
                .andExpect(jsonPath("$.name").value("Payment API"));

        mockMvc.perform(post("/api/v1/admin/services")
                        .header("Authorization", "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/services").header("Authorization", "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Payment API"));

        mockMvc.perform(get("/api/v1/services"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void calculatesAvailabilityAndDowntimePeriods() throws Exception {
        Instant now = Instant.now();
        MonitoredService service = new MonitoredService("Billing API", null,
                "http://localhost:8080/actuator/health", 3000, true);
        service.setCreatedAt(now.minus(2, ChronoUnit.DAYS));
        service = serviceRepository.save(service);

        Incident incident = new Incident(service, now.minus(2, ChronoUnit.HOURS), FailureType.TIMEOUT, "timeout");
        incident.setEndedAt(now.minus(1, ChronoUnit.HOURS));
        incident.setDurationSeconds(3600L);
        incident.setResolved(true);
        incidentRepository.save(incident);

        String token = login("admin", "admin123");
        String from = now.minus(1, ChronoUnit.DAYS).toString();
        String to = now.toString();

        mockMvc.perform(get("/api/v1/services/{id}/availability", service.getId())
                        .header("Authorization", "Bearer " + token)
                        .param("from", from)
                        .param("to", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.downtimeSeconds").value(3600))
                .andExpect(jsonPath("$.downtimePeriodsCount").value(1))
                .andExpect(jsonPath("$.availabilityPercent").value(closeTo(95.83, 0.05)));

        mockMvc.perform(get("/api/v1/services/{id}/downtimes", service.getId())
                        .header("Authorization", "Bearer " + token)
                        .param("from", from)
                        .param("to", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].durationSeconds").value(3600))
                .andExpect(jsonPath("$[0].failureType").value("TIMEOUT"));

        mockMvc.perform(get("/api/v1/availability")
                        .header("Authorization", "Bearer " + token)
                        .param("from", from)
                        .param("to", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceCount").value(1))
                .andExpect(jsonPath("$.services[0].serviceName").value("Billing API"));
    }

    @Test
    void rejectsInvalidPeriod() throws Exception {
        String token = login("admin", "admin123");
        mockMvc.perform(get("/api/v1/availability")
                        .header("Authorization", "Bearer " + token)
                        .param("from", "2026-06-16T00:00:00Z")
                        .param("to", "2026-06-15T00:00:00Z"))
                .andExpect(status().isBadRequest());
    }

    private String login(String username, String password) throws Exception {
        String response = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("username", username, "password", password))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode json = objectMapper.readTree(response);
        return json.get("accessToken").asText();
    }
}
