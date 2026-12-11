package com.bharatair.gui;

import com.bharatair.dto.ImportSummaryResponse;
import com.bharatair.repository.AbstractJdbcRepository.DatabaseMetadataInfo;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.AirfareIndexService;
import com.bharatair.service.AlertService;
import com.bharatair.service.DatasetImportService;
import com.bharatair.service.RecommendationService;
import com.bharatair.service.RouteFareService;
import com.bharatair.service.TravelAdvisorService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Main Swing JFrame providing tabbed navigation across all BharatAir Index features.
 */
public class BharatAirMainFrame extends JFrame {

    private final List<AbstractDashboardPanel> panels;
    private final DatasetImportService datasetImportService;
    private final RouteRepository routeRepository;
    private final JLabel headerDbBadge = new JLabel();
    private final JButton importBtn = new JButton("Import Dataset JSON...");
    private final JButton refreshAllBtn = new JButton("Refresh All");

    public BharatAirMainFrame(
            ConfigurableApplicationContext context,
            RouteRepository routeRepository,
            RouteFareService routeFareService,
            RecommendationService recommendationService,
            AirfareIndexService airfareIndexService,
            AlertService alertService,
            TravelAdvisorService travelAdvisorService,
            DatasetImportService datasetImportService
    ) {
        super("BharatAir Index — Java Swing & Pure JDBC Edition (SIH26056)");
        this.datasetImportService = datasetImportService;
        this.routeRepository = routeRepository;

        RouteExplorerPanel explorerPanel = new RouteExplorerPanel(routeRepository, routeFareService, recommendationService);
        PriceAlertsPanel alertsPanel = new PriceAlertsPanel(routeRepository, alertService);
        TravelAdvisorPanel advisorPanel = new TravelAdvisorPanel(travelAdvisorService);
        CompositeIndexPanel indexPanel = new CompositeIndexPanel(airfareIndexService, routeRepository);
        this.panels = List.of(explorerPanel, alertsPanel, advisorPanel, indexPanel);

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Route & Fare Explorer", explorerPanel);
        tabs.addTab("Price Alerts (CRUD)", alertsPanel);
        tabs.addTab("AI Travel Advisor", advisorPanel);
        tabs.addTab("Composite Index & JDBC", indexPanel);

        setLayout(new BorderLayout());
        add(buildHeaderBar(), BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        setSize(1120, 740);
        setMinimumSize(new java.awt.Dimension(920, 620));
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent e) {
                context.close();
                System.exit(0);
            }
        });

        refreshAllPanels();
    }

    private JPanel buildHeaderBar() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(new Color(17, 24, 39));
        header.setBorder(BorderFactory.createEmptyBorder(10, 14, 10, 14));

        JLabel title = new JLabel("BharatAir Index · Pure Java JDBC + Embedded H2 / MySQL");
        title.setForeground(Color.WHITE);
        title.setFont(new Font("SansSerif", Font.BOLD, 16));

        headerDbBadge.setForeground(new Color(167, 243, 208));
        headerDbBadge.setFont(new Font("SansSerif", Font.PLAIN, 12));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        left.setOpaque(false);
        left.add(title);
        left.add(headerDbBadge);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(importBtn);
        right.add(refreshAllBtn);

        importBtn.addActionListener(e -> chooseAndImportJson());
        refreshAllBtn.addActionListener(e -> refreshAllPanels());

        header.add(left, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private void refreshAllPanels() {
        DatabaseMetadataInfo meta = routeRepository.inspectDatabaseMetadata();
        headerDbBadge.setText("[" + meta.productName() + " via " + meta.driverName() + "]");
        for (AbstractDashboardPanel panel : panels) {
            panel.refreshData();
        }
    }

    private void chooseAndImportJson() {
        JFileChooser chooser = new JFileChooser(new File("../datasets"));
        chooser.setDialogTitle("Select India Airfare Index JSON Dataset");
        chooser.setFileFilter(new FileNameExtensionFilter("JSON Dataset Files", "json"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        importBtn.setEnabled(false);

        new SwingWorker<ImportSummaryResponse, Void>() {
            @Override
            protected ImportSummaryResponse doInBackground() throws Exception {
                return datasetImportService.importDataset(selected.toPath(), 500, null, false);
            }

            @Override
            protected void done() {
                importBtn.setEnabled(true);
                try {
                    ImportSummaryResponse res = get();
                    refreshAllPanels();
                    JOptionPane.showMessageDialog(
                            BharatAirMainFrame.this,
                            String.format("Imported %s\nRoutes: %d | Daily Stats: %d | Highlights: %d",
                                    res.file(), res.routesProcessed(), res.dailyProcessed(), res.highlightsProcessed()),
                            "Dataset Import Completed",
                            JOptionPane.INFORMATION_MESSAGE
                    );
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(
                            BharatAirMainFrame.this,
                            "Import failed: " + ex.getMessage(),
                            "Import Error",
                            JOptionPane.ERROR_MESSAGE
                    );
                }
            }
        }.execute();
    }
}
