package com.palais.platform;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/actuator/health")
public class HealthController {

    private final DataSource dataSource;

    public HealthController(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @GetMapping("/liveness")
    public ResponseEntity<Map<String, Object>> liveness() {
        return ResponseEntity.ok(Map.of("status", "UP", "timestamp", Instant.now().toString()));
    }

    @GetMapping("/readiness")
    public ResponseEntity<Map<String, Object>> readiness() {
        try (Connection conn = dataSource.getConnection()) {
            boolean valid = conn.isValid(2);
            if (!valid) {
                return ResponseEntity.status(503).body(Map.of("status", "DOWN", "db", "UNAVAILABLE"));
            }
            return ResponseEntity.ok(Map.of("status", "UP", "db", "UP", "timestamp", Instant.now().toString()));
        } catch (Exception e) {
            return ResponseEntity.status(503).body(Map.of("status", "DOWN", "db", "ERROR"));
        }
    }
}
