package com.bharatair.gui;

import com.bharatair.dto.CheapestDatesResponse;
import com.bharatair.dto.RouteFaresResponse;
import com.bharatair.dto.RouteFaresResponse.DailyFareBundle;
import com.bharatair.dto.RouteRecommendationResponse;
import com.bharatair.entity.RouteEntity;
import com.bharatair.exception.ResourceNotFoundException;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.RecommendationService;
import com.bharatair.service.RouteFareService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

/**
 * Screen 1: Route & Fare Explorer with input controls, KPI cards, daily statistics table, and chart.
 */
public class RouteExplorerPanel extends AbstractDashboardPanel {

    private final RouteRepository routeRepository;
    private final RouteFareService routeFareService;
    private final RecommendationService recommendationService;

    private final JComboBox<String> originCombo = new JComboBox<>();
    private final JComboBox<String> destCombo = new JComboBox<>();
    private final JTextField quoteField = new JTextField(9);
    private final JButton swapBtn = new JButton("⇄ Swap");
    private final JButton analyzeBtn = new JButton("Analyze Route");
    private final JLabel statusLabel = new JLabel("Select origin and destination to load fare analytics.");

    private final JLabel dealValue = new JLabel("—");
    private final JLabel dealSub = new JLabel("No route loaded");
    private final JLabel bookValue = new JLabel("—");
    private final JLabel bookSub = new JLabel("—");
    private final JLabel cheapValue = new JLabel("—");
    private final JLabel cheapSub = new JLabel("—");
    private final JLabel carbonValue = new JLabel("—");
    private final JLabel carbonSub = new JLabel("—");

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new String[]{"Date", "Flights", "Min (₹)", "Mean (₹)", "Median (₹)", "Max (₹)", "Cheapest Carrier", "CO₂ (kg)"},
            0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable fareTable = new JTable(tableModel);
    private final FareTrendChartPanel chartPanel = new FareTrendChartPanel();

    public RouteExplorerPanel(
            RouteRepository routeRepository,
            RouteFareService routeFareService,
            RecommendationService recommendationService
    ) {
        this.routeRepository = routeRepository;
        this.routeFareService = routeFareService;
        this.recommendationService = recommendationService;
        initLayout();
        wireEvents();
    }

    private void initLayout() {
        setLayout(new BorderLayout(10, 10));

        JPanel topControls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        topControls.setBackground(Color.WHITE);
        topControls.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)
        ));
        topControls.add(new JLabel("Origin:"));
        topControls.add(originCombo);
        topControls.add(swapBtn);
        topControls.add(new JLabel("Destination:"));
        topControls.add(destCombo);
        topControls.add(new JLabel("Live Quote (₹ optional):"));
        topControls.add(quoteField);
        analyzeBtn.setBackground(PRIMARY_ACCENT);
        analyzeBtn.setForeground(Color.WHITE);
        topControls.add(analyzeBtn);

        JPanel kpiStrip = new JPanel(new GridLayout(1, 4, 10, 10));
        kpiStrip.setOpaque(false);
        kpiStrip.add(createKpiCard("DEAL CHECK", dealValue, dealSub));
        kpiStrip.add(createKpiCard("BOOK OR WAIT", bookValue, bookSub));
        kpiStrip.add(createKpiCard("CHEAPEST DATE", cheapValue, cheapSub));
        kpiStrip.add(createKpiCard("LOWEST CO₂ OPTION", carbonValue, carbonSub));

        JPanel northPanel = new JPanel(new BorderLayout(8, 8));
        northPanel.setOpaque(false);
        northPanel.add(topControls, BorderLayout.NORTH);
        northPanel.add(kpiStrip, BorderLayout.CENTER);
        northPanel.add(statusLabel, BorderLayout.SOUTH);

        fareTable.setRowHeight(24);
        fareTable.getTableHeader().setReorderingAllowed(false);
        JScrollPane tableScroll = new JScrollPane(fareTable);
        tableScroll.setBorder(BorderFactory.createTitledBorder("Daily Fare Statistics & Flight Highlights (JDBC)"));

        JSplitPane centerSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, chartPanel, tableScroll);
        centerSplit.setResizeWeight(0.45);
        centerSplit.setBorder(null);

        add(northPanel, BorderLayout.NORTH);
        add(centerSplit, BorderLayout.CENTER);
    }

    private void wireEvents() {
        swapBtn.addActionListener(e -> {
            Object orig = originCombo.getSelectedItem();
            Object dest = destCombo.getSelectedItem();
            if (orig != null && dest != null) {
                originCombo.setSelectedItem(dest);
                destCombo.setSelectedItem(orig);
                loadSelectedRoute();
            }
        });
        analyzeBtn.addActionListener(e -> loadSelectedRoute());
    }

    @Override
    public void refreshData() {
        List<RouteEntity> routes = routeRepository.findAllOrdered();
        Set<String> codes = new TreeSet<>();
        for (RouteEntity r : routes) {
            codes.add(r.originCode());
            codes.add(r.destinationCode());
        }
        Object prevOrig = originCombo.getSelectedItem();
        Object prevDest = destCombo.getSelectedItem();
        originCombo.removeAllItems();
        destCombo.removeAllItems();
        for (String code : codes) {
            originCombo.addItem(code);
            destCombo.addItem(code);
        }
        if (prevOrig != null && codes.contains(prevOrig.toString())) {
            originCombo.setSelectedItem(prevOrig);
        } else if (codes.contains("BLR")) {
            originCombo.setSelectedItem("BLR");
        }
        if (prevDest != null && codes.contains(prevDest.toString())) {
            destCombo.setSelectedItem(prevDest);
        } else if (codes.contains("DEL")) {
            destCombo.setSelectedItem("DEL");
        } else if (codes.size() >= 2) {
            destCombo.setSelectedIndex(1);
        }

        if (!routes.isEmpty()) {
            loadSelectedRoute();
        } else {
            statusLabel.setText("No routes in database yet. Click 'Import Dataset JSON' above to load flight data.");
        }
    }

    private void loadSelectedRoute() {
        Object origObj = originCombo.getSelectedItem();
        Object destObj = destCombo.getSelectedItem();
        if (origObj == null || destObj == null) {
            return;
        }
        String origin = origObj.toString();
        String destination = destObj.toString();
        if (origin.equals(destination)) {
            JOptionPane.showMessageDialog(this, "Origin and destination must be different airports.", "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        Integer quotedFare = null;
        String quoteText = quoteField.getText().trim();
        if (!quoteText.isEmpty()) {
            try {
                int parsed = Integer.parseInt(quoteText);
                if (parsed <= 0) {
                    throw new NumberFormatException();
                }
                quotedFare = parsed;
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Please enter a positive integer fare in INR.", "Validation Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
        }

        String routeCode = origin + "-" + destination;
        try {
            RouteFaresResponse bundle = routeFareService.getRouteFares(routeCode);
            List<DailyFareBundle> dates = bundle.dates();
            LocalDate firstDate = dates.isEmpty() ? null : dates.get(0).departureDate();
            LocalDate lastDate = dates.isEmpty() ? null : dates.get(dates.size() - 1).departureDate();

            RouteRecommendationResponse recs = recommendationService.computeRecommendations(routeCode, firstDate, quotedFare);
            CheapestDatesResponse cheapest = recommendationService.computeCheapestDates(routeCode, firstDate, lastDate, firstDate);

            updateTableAndCards(bundle, recs, cheapest);
            statusLabel.setText("Loaded " + dates.size() + " daily JDBC records for " + routeCode + ".");
            statusLabel.setForeground(new Color(22, 101, 52));
        } catch (ResourceNotFoundException ex) {
            tableModel.setRowCount(0);
            chartPanel.setChartData(routeCode, List.of());
            resetKpis();
            statusLabel.setText("No direct flight records found in database for " + routeCode + ".");
            statusLabel.setForeground(new Color(180, 83, 9));
        } catch (Exception ex) {
            statusLabel.setText("Error loading route: " + ex.getMessage());
            statusLabel.setForeground(Color.RED);
        }
    }

    private void updateTableAndCards(
            RouteFaresResponse bundle,
            RouteRecommendationResponse recs,
            CheapestDatesResponse cheapest
    ) {
        tableModel.setRowCount(0);
        Double lowestCo2 = null;
        String lowestCo2Carrier = "—";
        for (DailyFareBundle d : bundle.dates()) {
            var s = d.stats();
            var cf = d.cheapestFlight();
            if (cf != null && cf.co2Kg() != null && cf.co2Kg() > 0 && (lowestCo2 == null || cf.co2Kg() < lowestCo2)) {
                lowestCo2 = cf.co2Kg();
                lowestCo2Carrier = cf.airline() + " (" + cf.flightNumber() + ")";
            }
            tableModel.addRow(new Object[]{
                    d.departureDate(),
                    s.flightCount(),
                    formatInr(s.minInr()),
                    formatInr(s.meanInr()),
                    formatInr(s.medianInr()),
                    formatInr(s.maxInr()),
                    cf != null ? cf.airline() + " · " + cf.flightNumber() : "—",
                    cf != null && cf.co2Kg() != null ? Math.round(cf.co2Kg()) : "—"
            });
        }

        chartPanel.setChartData(bundle.route().routeCode() + " (" + bundle.route().originAirport() + " → " + bundle.route().destinationAirport() + ")", bundle.dates());

        if (recs != null) {
            dealValue.setText(recs.dealCheck().recommendation());
            Double diff = recs.dealCheck().percentageDifference();
            dealSub.setText(diff != null
                    ? String.format("Eval %s vs typical %s (%+.1f%%)", formatInr(recs.dealCheck().currentFareInr()), formatInr(recs.dealCheck().typicalFareInr()), diff)
                    : "Insufficient baseline");
            bookValue.setText(recs.bookOrWait().recommendation());
            bookSub.setText("Confidence: " + recs.bookOrWait().confidence());
        }
        if (cheapest != null && cheapest.cheapestDate() != null) {
            var cd = cheapest.cheapestDate();
            cheapValue.setText(cd.date() + " · " + formatInr(cd.fareInr()));
            cheapSub.setText((cd.airline() != null ? cd.airline() : "Recorded") + " (" + cd.weekday() + ")");
        } else {
            cheapValue.setText("—");
            cheapSub.setText("No cheapest date");
        }
        if (lowestCo2 != null) {
            carbonValue.setText(Math.round(lowestCo2) + " kg CO₂");
            carbonSub.setText(lowestCo2Carrier);
        } else {
            carbonValue.setText("—");
            carbonSub.setText("No CO₂ records");
        }
    }

    private void resetKpis() {
        dealValue.setText("—");
        dealSub.setText("Not available");
        bookValue.setText("—");
        bookSub.setText("Not available");
        cheapValue.setText("—");
        cheapSub.setText("Not available");
        carbonValue.setText("—");
        carbonSub.setText("Not available");
    }
}
