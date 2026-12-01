package com.jobflow.integration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * Resolves PostgreSQL test database settings from process environment variables or the
 * repository-root {@code .env} file so integration tests never run against the main database
 * or rely on hardcoded credentials.
 */
public final class TestDatabaseCondition {

    private TestDatabaseCondition() {
    }

    public static boolean isConfigured() {
        String url = resolve("TEST_DB_URL", "jdbc:postgresql://localhost:5432/jobflow_test");
        String user = resolve("TEST_DB_USERNAME", "jobflow_user");
        String password = resolve("TEST_DB_PASSWORD", "");
        return !url.isBlank()
                && !user.isBlank()
                && !password.isBlank()
                && !password.startsWith("CHANGE_ME");
    }

    public static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",
                () -> resolve("TEST_DB_URL", "jdbc:postgresql://localhost:5432/jobflow_test"));
        registry.add("spring.datasource.username",
                () -> resolve("TEST_DB_USERNAME", "jobflow_user"));
        registry.add("spring.datasource.password",
                () -> resolve("TEST_DB_PASSWORD", ""));
        registry.add("jobflow.admin.email", () -> "admin@jobflow.local");
        registry.add("jobflow.admin.name", () -> "JobFlow Admin");
        registry.add("jobflow.admin.password", () -> "TestAdminPass123!");
    }

    public static String resolve(String key, String defaultValue) {
        String fromEnv = System.getenv(key);
        if (fromEnv != null && !fromEnv.isBlank()) {
            return fromEnv.trim();
        }
        String fromProp = System.getProperty(key);
        if (fromProp != null && !fromProp.isBlank()) {
            return fromProp.trim();
        }
        Map<String, String> dotEnv = loadDotEnv();
        String fromFile = dotEnv.get(key);
        if (fromFile != null && !fromFile.isBlank()) {
            return fromFile;
        }
        return defaultValue;
    }

    private static Map<String, String> loadDotEnv() {
        Map<String, String> values = new LinkedHashMap<>();
        Path[] candidates = new Path[] {
                Path.of("..", ".env"),
                Path.of(".env")
        };
        for (Path candidate : candidates) {
            if (Files.isRegularFile(candidate)) {
                try {
                    for (String rawLine : Files.readAllLines(candidate, StandardCharsets.UTF_8)) {
                        String line = rawLine.trim();
                        if (line.isEmpty() || line.startsWith("#")) {
                            continue;
                        }
                        int idx = line.indexOf('=');
                        if (idx > 0) {
                            String k = line.substring(0, idx).trim();
                            String v = line.substring(idx + 1).trim();
                            if ((v.startsWith("\"") && v.endsWith("\"") && v.length() >= 2)
                                    || (v.startsWith("'") && v.endsWith("'") && v.length() >= 2)) {
                                v = v.substring(1, v.length() - 1);
                            }
                            values.putIfAbsent(k, v);
                        }
                    }
                    break;
                } catch (IOException ignored) {
                    // Fall back to defaults when .env is unreadable
                }
            }
        }
        return values;
    }
}
