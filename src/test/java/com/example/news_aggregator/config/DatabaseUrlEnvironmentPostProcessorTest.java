package com.example.news_aggregator.config;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DatabaseUrlEnvironmentPostProcessorTest {

    @Test
    void splitsNeonStyleUrl() {
        Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor.toDatasourceProperties(
                "postgresql://app_user:s3cr%40t@ep-cool-name-123.us-east-2.aws.neon.tech/neondb"
                        + "?sslmode=require&channel_binding=require");

        assertEquals("jdbc:postgresql://ep-cool-name-123.us-east-2.aws.neon.tech/neondb?sslmode=require",
                props.get("spring.datasource.url"));
        assertEquals("app_user", props.get("spring.datasource.username"));
        assertEquals("s3cr@t", props.get("spring.datasource.password"));
    }

    @Test
    void keepsPort() {
        Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor.toDatasourceProperties(
                "postgres://u:p@localhost:5433/news");

        assertEquals("jdbc:postgresql://localhost:5433/news", props.get("spring.datasource.url"));
    }
}
