package com.example.monitoring;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class MonitoringDemoApplicationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void contextLoads() {
        // Spring context starts without errors
    }

    @Test
    void healthEndpointReturnsUp() {
        ResponseEntity<String> response = restTemplate
                .getForEntity("http://localhost:" + port + "/actuator/health", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"status\":\"UP\"");
    }

    @Test
    void prometheusEndpointExposesMetrics() {
        ResponseEntity<String> response = restTemplate
                .getForEntity("http://localhost:" + port + "/actuator/prometheus", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("orders_created_total");
        assertThat(response.getBody()).contains("jvm_memory_used_bytes");
    }

    @Test
    void livenessProbeEndpointWorks() {
        ResponseEntity<String> response = restTemplate
                .getForEntity("http://localhost:" + port + "/actuator/health/liveness", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("CORRECT");  // LivenessState.CORRECT
    }

    @Test
    void readinessProbeEndpointWorks() {
        ResponseEntity<String> response = restTemplate
                .getForEntity("http://localhost:" + port + "/actuator/health/readiness", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void canCreateAndProcessOrder() {
        // Create order
        String body = """
                {"product": "Test Laptop", "quantity": 1, "price": 999.99}
                """;
        ResponseEntity<String> createResponse = restTemplate.postForEntity(
                "http://localhost:" + port + "/api/orders",
                new org.springframework.http.HttpEntity<>(body,
                        new org.springframework.http.HttpHeaders() {{ setContentType(org.springframework.http.MediaType.APPLICATION_JSON); }}),
                String.class);
        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(createResponse.getBody()).contains("Test Laptop");
    }
}
