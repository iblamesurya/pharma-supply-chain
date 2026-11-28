package com.example.gateway;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
public class GatewayController {

    @GetMapping("/")
    public Map<String, Object> index() {
        return Map.of(
                "service", "api-gateway",
                "status", "UP",
                "message", "Apothecary Express API Gateway is running",
                "routes", List.of("/auth/**", "/users/**", "/medicines/**", "/orders/**", "/actuator/health")
        );
    }
}
