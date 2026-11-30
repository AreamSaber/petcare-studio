package com.petcare;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.petcare.common.api.Result;
import com.petcare.config.JacksonConfig;
import com.petcare.controller.HealthController;
import com.petcare.mapper.HealthCheckMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class Phase1SmokeTest {

    private static final String SEED_BCRYPT_HASH =
            "$2b$10$XzVmb32Aa6xr6hswYK729.NMVOWsNgVZRbLq0JqyetsgtN3w9t/zS";

    @Test
    void seedDemoPasswordHashShouldMatchSpringSecurityBCrypt() {
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        assertThat(encoder.matches("PetCare@2026", SEED_BCRYPT_HASH)).isTrue();
        assertThat(encoder.matches("WrongPassword", SEED_BCRYPT_HASH)).isFalse();
    }

    @Test
    void healthControllerReturnsUpWhenDatabaseReachable() {
        HealthCheckMapper mapper = mock(HealthCheckMapper.class);
        when(mapper.pingDatabase()).thenReturn(1);
        when(mapper.countTables()).thenReturn(19);

        HealthController controller = new HealthController(mapper);
        ResponseEntity<Result<Map<String, Object>>> response = controller.health();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(0);
        assertThat(response.getBody().getData()).containsEntry("status", "UP");
        assertThat(response.getBody().getData()).containsEntry("database", "UP");
        assertThat(response.getBody().getData()).containsEntry("tableCount", 19);
    }

    @Test
    void healthControllerReturns503WhenDatabaseThrows() {
        HealthCheckMapper mapper = mock(HealthCheckMapper.class);
        when(mapper.pingDatabase()).thenThrow(new RuntimeException("Connection refused"));

        HealthController controller = new HealthController(mapper);
        ResponseEntity<Result<Map<String, Object>>> response = controller.health();

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(99999);
    }

    @Test
    void jacksonConfigFormatsDateAndTimeAsSpecified() throws Exception {
        JacksonConfig config = new JacksonConfig();
        Jackson2ObjectMapperBuilder builder = new Jackson2ObjectMapperBuilder();
        config.jackson2ObjectMapperBuilderCustomizer().customize(builder);
        ObjectMapper objectMapper = builder.build();

        String dtJson = objectMapper.writeValueAsString(LocalDateTime.of(2026, 12, 1, 14, 30, 5));
        String dJson = objectMapper.writeValueAsString(LocalDate.of(2026, 12, 1));
        String tJson = objectMapper.writeValueAsString(LocalTime.of(14, 30));

        assertThat(dtJson).isEqualTo("\"2026-12-01 14:30:05\"");
        assertThat(dJson).isEqualTo("\"2026-12-01\"");
        assertThat(tJson).isEqualTo("\"14:30\"");
    }
}
