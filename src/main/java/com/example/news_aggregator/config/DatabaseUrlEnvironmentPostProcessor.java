package com.example.news_aggregator.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Lets the app take Neon's connection string as-is.
 *
 * Neon (and most Postgres hosts) hand out {@code postgresql://user:pass@host/db?sslmode=require},
 * but JDBC wants {@code jdbc:postgresql://host/db} with the credentials passed separately.
 * When DATABASE_URL_UNPOOLED or DATABASE_URL is in that form, this splits it into the
 * spring.datasource.* properties. A value already starting with jdbc: is left alone, so the
 * DATABASE_URL / DATABASE_USER / DATABASE_PASSWORD setup keeps working.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

    // Prefer the direct connection: Hikari already pools, so Neon's PgBouncer layer adds nothing.
    private static final String[] SOURCES = {"DATABASE_URL_UNPOOLED", "DATABASE_URL"};

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        for (String name : SOURCES) {
            String value = clean(name, environment.getProperty(name));
            if (value != null && (value.startsWith("postgres://") || value.startsWith("postgresql://"))) {
                environment.getPropertySources().addFirst(
                        new MapPropertySource("neonDatabaseUrl", toDatasourceProperties(value)));
                return;
            }
        }
        String configuredUrl;
        try {
            configuredUrl = environment.getProperty("spring.datasource.url");
        } catch (IllegalArgumentException unresolvedPlaceholder) {
            configuredUrl = null;
        }
        if (configuredUrl == null || configuredUrl.isBlank() || !configuredUrl.startsWith("jdbc:")) {
            // Fail with a readable reason instead of a placeholder-resolution stack trace
            throw new IllegalStateException("No usable database URL: set DATABASE_URL_UNPOOLED or DATABASE_URL "
                    + "to the Postgres connection string (postgresql://... or jdbc:postgresql://...), "
                    + "or run with the 'local' profile.");
        }
    }

    /**
     * Tolerates values pasted from a .env file into a dashboard: surrounding whitespace, quotes,
     * or the whole NAME=value line. A quoted value used to slip past the check and stop startup.
     */
    static String clean(String name, String value) {
        if (value == null) {
            return null;
        }
        String v = value.strip();
        if (v.startsWith(name + "=")) {
            v = v.substring(name.length() + 1).strip();
        }
        if (v.length() >= 2 && (v.charAt(0) == '"' || v.charAt(0) == '\'') && v.charAt(v.length() - 1) == v.charAt(0)) {
            v = v.substring(1, v.length() - 1).strip();
        }
        return v;
    }

    static Map<String, Object> toDatasourceProperties(String databaseUrl) {
        URI uri = URI.create(databaseUrl);
        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() != -1) {
            jdbc.append(':').append(uri.getPort());
        }
        jdbc.append(uri.getRawPath());

        // pgjdbc doesn't understand libpq's channel_binding; it negotiates SCRAM on its own.
        String query = uri.getRawQuery() == null ? "" : Stream.of(uri.getRawQuery().split("&"))
                .filter(param -> !param.startsWith("channel_binding="))
                .collect(Collectors.joining("&"));
        if (!query.isEmpty()) {
            jdbc.append('?').append(query);
        }

        Map<String, Object> props = new HashMap<>();
        props.put("spring.datasource.url", jdbc.toString());
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            props.put("spring.datasource.username", decode(colon < 0 ? userInfo : userInfo.substring(0, colon)));
            if (colon >= 0) {
                props.put("spring.datasource.password", decode(userInfo.substring(colon + 1)));
            }
        }
        return props;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
