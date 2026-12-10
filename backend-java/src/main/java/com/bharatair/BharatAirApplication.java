package com.bharatair;

import com.bharatair.config.AppProperties;
import java.util.Map;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Main Spring Boot entry point for BharatAir Index Backend (SIH26056).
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
        SpringApplication.run(BharatAirApplication.class, args);
    }

    static boolean isCliImportMode(String[] args) {
        if (args == null) {
            return false;
        }
        for (String arg : args) {
            if ("--import".equals(arg) || "--import=true".equalsIgnoreCase(arg)) {
                return true;
            }
        }
        return false;
    }
}
