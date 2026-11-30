package com.petcare.controller;

import com.petcare.common.api.Result;
import com.petcare.mapper.HealthCheckMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class HealthController {

    private final HealthCheckMapper healthCheckMapper;

    @GetMapping("/health")
    public ResponseEntity<Result<Map<String, Object>>> health() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("service", "petcare-backend");
        payload.put("architecture", "SSM (Spring Boot 3 + Spring MVC + MyBatis-Plus)");
        try {
            Integer ping = healthCheckMapper.pingDatabase();
            Integer tableCount = healthCheckMapper.countTables();
            boolean dbUp = Integer.valueOf(1).equals(ping);
            payload.put("status", dbUp ? "UP" : "DEGRADED");
            payload.put("database", dbUp ? "UP" : "DOWN");
            payload.put("tableCount", tableCount != null ? tableCount : 0);
            if (!dbUp) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                        .body(Result.fail(99999, "数据库连接异常"));
            }
            return ResponseEntity.ok(Result.ok(payload));
        } catch (Exception ex) {
            payload.put("status", "DOWN");
            payload.put("database", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Result.fail(99999, "数据库连接不可用"));
        }
    }
}
