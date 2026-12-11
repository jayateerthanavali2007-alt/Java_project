package com.bharatair;

import com.bharatair.config.AppProperties;
import com.bharatair.gui.BharatAirSwingApp;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main Spring Boot entry point for BharatAir Index Backend (SIH26056).
 *
 * <ul>
 *   <li>Default: starts the REST API web server on port 8000.</li>
 *   <li>{@code --import}: runs on-demand CLI JSON dataset ingestion and exits.</li>
 *   <li>{@code --gui}: launches the Java Swing desktop GUI backed by pure JDBC.</li>
 * </ul>
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(AppProperties.class)
public class BharatAirApplication {

    public static void main(String[] args) {
        if (isCliImportMode(args)) {
            SpringApplication app = new SpringApplication(BharatAirApplication.class);
            app.setWebApplicationType(WebApplicationType.NONE);
            app.setDefaultProperties(Map.of(
                    "bharatair.alerts.scheduler.enabled", "false"
            ));
            ConfigurableApplicationContext context = app.run(args);
            int exitCode = SpringApplication.exit(context, () -> 0);
            System.exit(exitCode);
            return;
        }
        if (isGuiMode(args)) {
            BharatAirSwingApp.launch(args);
            return;
        }
        SpringApplication.run(BharatAirApplication.class, args);
    }

    static boolean isCliImportMode(String[] args) {
        return hasFlag(args, "--import");
    }

    static boolean isGuiMode(String[] args) {
        return hasFlag(args, "--gui");
    }

    private static boolean hasFlag(String[] args, String flag) {
        if (args == null) {
            return false;
        }
        for (String arg : args) {
            if (flag.equals(arg) || (flag + "=true").equalsIgnoreCase(arg)) {
                return true;
            }
        }
        return false;
    }
}
