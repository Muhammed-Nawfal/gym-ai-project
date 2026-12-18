package com.gymai.backend.controller;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Cheap, public "is the server up?" endpoint.
 *
 * Used for the hosting platform's health check and by the web app to wake a sleeping
 * free-tier server as soon as the page opens. It deliberately doesn't touch the database,
 * so a database hiccup can't make the platform think the app itself is down.
 */
@RestController
public class HealthController {

    @GetMapping("/api/health")
    public Map<String, String> health() {
        return Map.of("status", "UP");
    }
}
