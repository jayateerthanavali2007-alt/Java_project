package com.bharatair.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.Profiles;
import org.springframework.core.env.StandardEnvironment;

/**
 * Loads variables from a local `.env` file into the Spring {@link ConfigurableEnvironment}
 * before configuration properties and datasource settings are resolved.
 *
 * <p>Precedence: OS/system environment variables and command-line arguments take priority over `.env`
 * values, while `.env` supplies defaults for `${VAR:...}` placeholders in `application.properties`.
 * Disabled when the `test` profile is active so test runs remain isolated.
 */
public class DotenvEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final String PROPERTY_SOURCE_NAME = "bharatairDotenv";

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER - 1;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (environment.acceptsProfiles(Profiles.of("test"))) {
            return;
        }
        Path envFile = resolveDotenvPath();
        Map<String, Object> parsed = envFile != null ? parseDotenv(envFile) : Map.of();
        if (!parsed.isEmpty()) {
            MutablePropertySources sources = environment.getPropertySources();
            MapPropertySource dotenvSource = new MapPropertySource(PROPERTY_SOURCE_NAME, parsed);
            if (sources.contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
                sources.addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, dotenvSource);
            } else {
                sources.addLast(dotenvSource);
            }
        }

        if (shouldActivateMysqlProfile(environment)) {
            environment.addActiveProfile("mysql");
        }
    }

    static boolean shouldActivateMysqlProfile(ConfigurableEnvironment environment) {
        if (environment.acceptsProfiles(Profiles.of("test", "mysql"))) {
            return false;
        }
        String dbMode = environment.getProperty("DB_MODE", "");
        return "mysql".equalsIgnoreCase(dbMode.trim());
    }

    static Path resolveDotenvPath() {
        for (Path candidate : List.of(Path.of(".env"), Path.of("backend-java", ".env"))) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    static Map<String, Object> parseDotenv(Path path) {
        Map<String, Object> entries = new LinkedHashMap<>();
        List<String> lines;
        try {
            lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return entries;
        }

        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (i == 0 && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
                line = line.substring(1);
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (trimmed.startsWith("export ")) {
                trimmed = trimmed.substring("export ".length()).trim();
            }
            int eqIdx = trimmed.indexOf('=');
            if (eqIdx <= 0) {
                continue;
            }
            String key = trimmed.substring(0, eqIdx).trim();
            if (key.isEmpty()) {
                continue;
            }
            String rawValue = trimmed.substring(eqIdx + 1).trim();
            String value = stripMatchingQuotes(rawValue);
            if (!value.isEmpty()) {
                entries.put(key, value);
            }
        }
        return entries;
    }

    private static String stripMatchingQuotes(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
                return value.substring(1, value.length() - 1);
            }
        }
        return value;
    }
}
