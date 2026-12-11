package com.bharatair.gui;

import com.bharatair.BharatAirApplication;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.AirfareIndexService;
import com.bharatair.service.AlertService;
import com.bharatair.service.DatasetImportService;
import com.bharatair.service.RecommendationService;
import com.bharatair.service.RouteFareService;
import com.bharatair.service.TravelAdvisorService;
import java.awt.EventQueue;
import javax.swing.UIManager;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Standalone entry point for the BharatAir Index Java Swing Desktop GUI.
 * Can be launched directly from an IDE or via `java -jar bharatair-backend-2.0.0.jar --gui`.
 */
public final class BharatAirSwingApp {

    private BharatAirSwingApp() {
    }

    public static void main(String[] args) {
        launch(args);
    }

    public static void launch(String[] args) {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
            // Fall back to default Swing L&F
        }

        ConfigurableApplicationContext context = new SpringApplicationBuilder(BharatAirApplication.class)
                .headless(false)
                .web(WebApplicationType.NONE)
                .properties("bharatair.alerts.scheduler.enabled=false")
                .run(args != null ? args : new String[0]);

        RouteRepository routeRepository = context.getBean(RouteRepository.class);
        RouteFareService routeFareService = context.getBean(RouteFareService.class);
        RecommendationService recommendationService = context.getBean(RecommendationService.class);
        AirfareIndexService airfareIndexService = context.getBean(AirfareIndexService.class);
        AlertService alertService = context.getBean(AlertService.class);
        TravelAdvisorService travelAdvisorService = context.getBean(TravelAdvisorService.class);
        DatasetImportService datasetImportService = context.getBean(DatasetImportService.class);

        EventQueue.invokeLater(() -> {
            BharatAirMainFrame frame = new BharatAirMainFrame(
                    context,
                    routeRepository,
                    routeFareService,
                    recommendationService,
                    airfareIndexService,
                    alertService,
                    travelAdvisorService,
                    datasetImportService
            );
            frame.setVisible(true);
        });
    }
}
