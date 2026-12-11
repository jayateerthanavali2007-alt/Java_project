package com.bharatair.gui;

import com.bharatair.dto.AirfareIndexResponse;
import com.bharatair.dto.AirfareIndexResponse.RouteBreakdownItem;
import com.bharatair.repository.AbstractJdbcRepository.DatabaseMetadataInfo;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.AirfareIndexService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

/**
 * Screen 4: BharatAir Composite Index & JDBC Database Metadata Inspector.
 */
public class CompositeIndexPanel extends AbstractDashboardPanel {

    private final AirfareIndexService airfareIndexService;
    private final RouteRepository routeRepository;

    private final JLabel indexValueLbl = new JLabel("—");
    private final JLabel indexSubLbl = new JLabel("—");
    private final JLabel marketFareLbl = new JLabel("—");
    private final JLabel marketSubLbl = new JLabel("—");
    private final JLabel dbRowsLbl = new JLabel("—");
    private final JLabel dbRowsSubLbl = new JLabel("—");
    private final JLabel jdbcDriverLbl = new JLabel("—");
    private final JLabel jdbcUrlLbl = new JLabel("—");

    private final JButton refreshBtn = new JButton("Refresh Composite Index");
    private final DefaultTableModel breakdownModel = new DefaultTableModel(
            new String[]{"Route", "Configured Weight", "Normalized Weight", "Base Fare (₹)", "Current Fare (₹)", "Price Relative", "Index Contribution"},
            0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable breakdownTable = new JTable(breakdownModel);

    public CompositeIndexPanel(AirfareIndexService airfareIndexService, RouteRepository routeRepository) {
        this.airfareIndexService = airfareIndexService;
        this.routeRepository = routeRepository;
        initLayout();
        refreshBtn.addActionListener(e -> refreshData());
    }

    private void initLayout() {
        setLayout(new BorderLayout(10, 10));

        JPanel kpiStrip = new JPanel(new GridLayout(1, 4, 10, 10));
        kpiStrip.setOpaque(false);
        kpiStrip.add(createKpiCard("BHARATAIR COMPOSITE INDEX", indexValueLbl, indexSubLbl));
        kpiStrip.add(createKpiCard("WEIGHTED MARKET FARE", marketFareLbl, marketSubLbl));
        kpiStrip.add(createKpiCard("DATABASE COVERAGE", dbRowsLbl, dbRowsSubLbl));
        kpiStrip.add(createKpiCard("JDBC ENGINE", jdbcDriverLbl, jdbcUrlLbl));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        toolbar.setOpaque(false);
        refreshBtn.setBackground(PRIMARY_ACCENT);
        refreshBtn.setForeground(Color.WHITE);
        toolbar.add(refreshBtn);

        JPanel north = new JPanel(new BorderLayout(8, 8));
        north.setOpaque(false);
        north.add(kpiStrip, BorderLayout.CENTER);
        north.add(toolbar, BorderLayout.SOUTH);

        breakdownTable.setRowHeight(24);
        breakdownTable.getTableHeader().setReorderingAllowed(false);
        JScrollPane scroll = new JScrollPane(breakdownTable);
        scroll.setBorder(BorderFactory.createTitledBorder("18-Route Composite Basket Breakdown"));

        add(north, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
    }

    @Override
    public void refreshData() {
        DatabaseMetadataInfo meta = routeRepository.inspectDatabaseMetadata();
        jdbcDriverLbl.setText(meta.productName() + " " + meta.productVersion());
        jdbcUrlLbl.setText(meta.driverName() + " · " + meta.sanitizedUrl());

        AirfareIndexResponse idx = airfareIndexService.computeAirfareIndex();
        if (idx.latest() != null) {
            indexValueLbl.setText(String.valueOf(idx.latest().indexValue()));
            indexSubLbl.setText("Base " + idx.baseDate() + " = 100 · Daily change " + (idx.dailyChange() >= 0 ? "+" : "") + idx.dailyChange());
            marketFareLbl.setText(formatInr(idx.latest().weightedAvgFareInr()));
            marketSubLbl.setText(idx.latest().activeRoutes() + "/" + idx.latest().totalBasketRoutes() + " basket routes active");
        } else {
            indexValueLbl.setText("—");
            indexSubLbl.setText("No index observations yet");
            marketFareLbl.setText("—");
            marketSubLbl.setText("—");
        }
        if (idx.dataFreshness() != null) {
            var df = idx.dataFreshness();
            dbRowsLbl.setText(df.totalRoutesInDb() + " routes");
            dbRowsSubLbl.setText(df.totalDailyRecordsInDb() + " daily rows · " + df.totalFlightsObserved() + " flights");
        }

        breakdownModel.setRowCount(0);
        if (idx.routeBreakdown() != null) {
            for (RouteBreakdownItem item : idx.routeBreakdown()) {
                breakdownModel.addRow(new Object[]{
                        item.routeCode(),
                        item.configuredWeight(),
                        item.normalizedWeight(),
                        formatInr(item.baseFareInr()),
                        formatInr(item.currentFareInr()),
                        item.priceRelative(),
                        item.indexContribution()
                });
            }
        }
    }
}
