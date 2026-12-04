package com.example.jobTracker;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lets the API use Neon's connection strings as they are. `neon env pull` (and
 * Neon's integrations) provide URLs like
 * {@code postgresql://user:password@host/db?sslmode=require&channel_binding=require},
 * which Spring can't read; this turns them into spring.datasource.* settings.
 *
 * <p>The direct URL ({@code DATABASE_URL_UNPOOLED}) is preferred: Hibernate
 * updates the schema at startup, which needs a direct connection, and the app
 * keeps its own small connection pool. {@code DATABASE_URL} (pooled) is the
 * fallback. An explicit {@code DB_URL} (JDBC form) always wins.
 */
public class NeonDatabaseUrl implements EnvironmentPostProcessor, Ordered {

    static final String SOURCE_NAME = "neonDatabaseUrl";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        // Tests use their own in-memory database, whatever is in the shell.
        if (environment.matchesProfiles("test")) return;
        if (hasText(environment.getProperty("DB_URL"))) return;
        String url = environment.getProperty("DATABASE_URL_UNPOOLED");
        if (!hasText(url)) url = environment.getProperty("DATABASE_URL");
        if (!hasText(url)) return;
        environment.getPropertySources().addFirst(new MapPropertySource(SOURCE_NAME, toDataSourceProperties(url)));
    }

    /** spring.datasource.url / username / password for a postgres:// or postgresql:// URL. */
    static Map<String, Object> toDataSourceProperties(String databaseUrl) {
        URI uri = URI.create(databaseUrl.trim());
        if (!"postgresql".equals(uri.getScheme()) && !"postgres".equals(uri.getScheme())) {
            throw new IllegalArgumentException("DATABASE_URL must start with postgresql:// or postgres://");
        }

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() != -1) jdbc.append(':').append(uri.getPort());
        jdbc.append(uri.getRawPath() == null || uri.getRawPath().isEmpty() ? "/" : uri.getRawPath());

        List<String> params = new ArrayList<>();
        if (uri.getRawQuery() != null) {
            for (String param : uri.getRawQuery().split("&")) {
                if (param.isEmpty()) continue;
                // libpq's name for this option; the JDBC driver calls it channelBinding.
                params.add(param.startsWith("channel_binding=") ? "channelBinding=" + param.substring(16) : param);
            }
        }
        if (params.stream().noneMatch(p -> p.startsWith("sslmode="))) params.add("sslmode=require");
        jdbc.append('?').append(String.join("&", params));

        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put("spring.datasource.url", jdbc.toString());
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            properties.put("spring.datasource.username", decode(colon < 0 ? userInfo : userInfo.substring(0, colon)));
            if (colon >= 0) properties.put("spring.datasource.password", decode(userInfo.substring(colon + 1)));
        }
        return properties;
    }

    /** After application.properties is loaded, so DB_URL there or in the environment is visible. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
