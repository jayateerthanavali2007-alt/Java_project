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
import static org.junit.jupiter.api.Assertions.assertTrue;

class DotenvEnvironmentPostProcessorTest {

    @TempDir
    Path tempDir;

    @Test
    void parsesDotenvQuotesCommentsBomAndBackslashes() throws Exception {
        Path envFile = tempDir.resolve(".env");
        String content = "\uFEFF# Comment line\n"
                + "MYSQLHOST=localhost\n"
                + "export MYSQLPORT=3306\n"
                + "MYSQLUSER='root'\n"
                + "MYSQLPASSWORD=\"p@ss\\word!\"\n"
                + "EMPTY_KEY=\n"
                + "MYSQLDATABASE=bharatair_db\n";
        Files.writeString(envFile, content, StandardCharsets.UTF_8);

        Map<String, Object> parsed = DotenvEnvironmentPostProcessor.parseDotenv(envFile);
        assertEquals("localhost", parsed.get("MYSQLHOST"));
        assertEquals("3306", parsed.get("MYSQLPORT"));
        assertEquals("root", parsed.get("MYSQLUSER"));
        assertEquals("p@ss\\word!", parsed.get("MYSQLPASSWORD"));
        assertEquals("bharatair_db", parsed.get("MYSQLDATABASE"));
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
                        Map.of("MYSQLHOST", "override-host"))
        );
        env.getPropertySources().addAfter(
                StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                new MapPropertySource(DotenvEnvironmentPostProcessor.PROPERTY_SOURCE_NAME,
                        Map.of("MYSQLHOST", "dotenv-host", "MYSQLDATABASE", "bharatair_db"))
        );

        assertEquals("override-host", env.getProperty("MYSQLHOST"));
        assertEquals("bharatair_db", env.getProperty("MYSQLDATABASE"));
    }

    @Test
    void h2RemainsDefaultUnlessMysqlExplicitlyRequested() {
        StandardEnvironment unsetMode = new StandardEnvironment();
        assertFalse(DotenvEnvironmentPostProcessor.shouldActivateMysqlProfile(unsetMode));

        StandardEnvironment localDefault = new StandardEnvironment();
        localDefault.getPropertySources().addFirst(new MapPropertySource("testMap", Map.of("DB_MODE", "h2")));
        assertFalse(DotenvEnvironmentPostProcessor.shouldActivateMysqlProfile(localDefault));

        StandardEnvironment mysqlExplicit = new StandardEnvironment();
        mysqlExplicit.getPropertySources().addFirst(new MapPropertySource("testMap", Map.of("DB_MODE", "mysql")));
        assertTrue(DotenvEnvironmentPostProcessor.shouldActivateMysqlProfile(mysqlExplicit));
    }
}
