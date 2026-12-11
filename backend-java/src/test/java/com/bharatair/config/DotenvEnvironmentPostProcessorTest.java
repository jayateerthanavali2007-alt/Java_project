package com.bharatair.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class DotenvEnvironmentPostProcessorTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesDotenvQuotesCommentsBomAndBackslashes() throws Exception {
        Path envFile = tempDir.resolve(".env");
        String content = "\uFEFF# Comment line\n"
                + "BHARATAIR_H2_PATH=./data/bharatair_db\n"
                + "export PORT=8000\n"
                + "SMTP_USER='alerts@example.com'\n"
                + "GROQ_API_KEY=\"secret\\key!\"\n"
                + "EMPTY_KEY=\n"
                + "CORS_ORIGINS=http://localhost:5173\n";
        Files.writeString(envFile, content, StandardCharsets.UTF_8);

        Map<String, Object> parsed = DotenvEnvironmentPostProcessor.parseDotenv(envFile);
        assertEquals("./data/bharatair_db", parsed.get("BHARATAIR_H2_PATH"));
        assertEquals("8000", parsed.get("PORT"));
        assertEquals("alerts@example.com", parsed.get("SMTP_USER"));
        assertEquals("secret\\key!", parsed.get("GROQ_API_KEY"));
        assertEquals("http://localhost:5173", parsed.get("CORS_ORIGINS"));
        assertFalse(parsed.containsKey("EMPTY_KEY"));
    }

    @Test
    void skipsLoadingDuringTestProfile() {
        StandardEnvironment env = new StandardEnvironment();
        env.setActiveProfiles("test");

        DotenvEnvironmentPostProcessor processor = new DotenvEnvironmentPostProcessor();
        processor.postProcessEnvironment(env, new SpringApplication());

        assertNull(env.getPropertySources().get(DotenvEnvironmentPostProcessor.PROPERTY_SOURCE_NAME));
    }

    @Test
    void systemEnvironmentOverridesDotenvDefaults() {
        StandardEnvironment env = new StandardEnvironment();
        env.getPropertySources().addFirst(
                new MapPropertySource(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                        Map.of("BHARATAIR_H2_PATH", "/app/data/bharatair_db"))
        );
        env.getPropertySources().addAfter(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new MapPropertySource(DotenvEnvironmentPostProcessor.PROPERTY_SOURCE_NAME,
                        Map.of("BHARATAIR_H2_PATH", "./data/bharatair_db", "PORT", "8000"))
        );

        assertEquals("/app/data/bharatair_db", env.getProperty("BHARATAIR_H2_PATH"));
        assertEquals("8000", env.getProperty("PORT"));
    }
}
