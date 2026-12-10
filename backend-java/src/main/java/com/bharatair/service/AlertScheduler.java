package com.bharatair.service;

import com.bharatair.config.AppProperties;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Optional scheduled price alert evaluator (replaces lifespan loop in main.py and check_alerts.py).
 */
@Component
public class AlertScheduler {

    private static final Logger log = LoggerFactory.getLogger(AlertScheduler.class);

    private final AppProperties appProperties;
    private final AlertService alertService;

    public AlertScheduler(AppProperties appProperties, AlertService alertService) {
        this.appProperties = appProperties;
        this.alertService = alertService;
    }

    @Scheduled(
            fixedDelayString = "${bharatair.alerts.scheduler.interval-minutes:60}",
            initialDelayString = "${bharatair.alerts.scheduler.interval-minutes:60}",
            timeUnit = TimeUnit.MINUTES
    )
    public void runScheduledCheck() {
        if (!appProperties.getAlerts().getScheduler().isEnabled()) {
            return;
        }
        try {
            alertService.checkPriceAlerts();
        } catch (Exception ex) {
            log.warn("Background alert check error: {}", ex.getMessage());
        }
    }
}
