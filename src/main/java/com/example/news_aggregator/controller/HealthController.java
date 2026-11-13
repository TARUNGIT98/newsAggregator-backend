package com.example.news_aggregator.controller;

import com.example.news_aggregator.service.TextEmbeddingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Cheap liveness check for Render's health check and for the frontend to wake a sleeping
 * free-tier instance. Deliberately touches neither the database nor NewsAPI.
 */
@RestController
public class HealthController {

    private final TextEmbeddingService embeddings;

    public HealthController(TextEmbeddingService embeddings) {
        this.embeddings = embeddings;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        return Map.of("status", "ok", "rankingReady", embeddings.isReady());
    }
}
