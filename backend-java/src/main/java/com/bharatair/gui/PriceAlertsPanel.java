package com.bharatair.gui;

import com.bharatair.dto.AlertResponse;
import com.bharatair.dto.AlertResponse.AlertCheckSummaryResponse;
import com.bharatair.dto.CreateAlertRequest;
import com.bharatair.entity.RouteEntity;
import com.bharatair.model.AlertType;
import com.bharatair.repository.RouteRepository;
import com.bharatair.service.AlertService;
import com.bharatair.util.ValidationUtil;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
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
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

/**
 * Screen 2: Full Price Alerts CRUD & polymorphic alert rule evaluator backed by JDBC.
 */
public class PriceAlertsPanel extends AbstractDashboardPanel {

    private static final String DESKTOP_CLIENT_ID = "bharatair-swing-desktop";

    private final RouteRepository routeRepository;
    private final AlertService alertService;

    private final JComboBox<String> originCombo = new JComboBox<>();
    private final JComboBox<String> destCombo = new JComboBox<>();
    private final JTextField dateField = new JTextField("2026-12-06", 10);
    private final JTextField emailField = new JTextField(16);
    private final JComboBox<AlertType> typeCombo = new JComboBox<>(AlertType.values());
    private final JTextField thresholdField = new JTextField("10000", 8);

    private final JButton createBtn = new JButton("Create Alert");
    private final JButton toggleBtn = new JButton("Pause / Activate Selected");
    private final JButton deleteBtn = new JButton("Delete Selected");
    private final JButton checkBtn = new JButton("Evaluate Alerts Now");
    private final JLabel feedbackLabel = new JLabel("Manage price drop alerts stored in the database.");

    private final DefaultTableModel alertTableModel = new DefaultTableModel(
            new String[]{"ID", "Route", "Travel Date", "Condition", "Baseline", "Last Fare", "Email", "Active", "Status"},
            0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable alertTable = new JTable(alertTableModel);

    public PriceAlertsPanel(RouteRepository routeRepository, AlertService alertService) {
        this.routeRepository = routeRepository;
        this.alertService = alertService;
        initLayout();
        wireEvents();
    }

    private void initLayout() {
        setLayout(new BorderLayout(10, 10));

        JPanel formPanel = new JPanel(new GridBagLayout());
        formPanel.setBackground(Color.WHITE);
        formPanel.setBorder(BorderFactory.createTitledBorder("Create New Price Alert"));
        GridBagConstraints gc = new GridBagConstraints();
        gc.insets = new Insets(4, 6, 4, 6);
        gc.anchor = GridBagConstraints.WEST;

        gc.gridx = 0; gc.gridy = 0; formPanel.add(new JLabel("Origin:"), gc);
        gc.gridx = 1; formPanel.add(originCombo, gc);
        gc.gridx = 2; formPanel.add(new JLabel("Destination:"), gc);
        gc.gridx = 3; formPanel.add(destCombo, gc);
        gc.gridx = 4; formPanel.add(new JLabel("Travel Date (YYYY-MM-DD):"), gc);
        gc.gridx = 5; formPanel.add(dateField, gc);

        gc.gridx = 0; gc.gridy = 1; formPanel.add(new JLabel("Email:"), gc);
        gc.gridx = 1; gc.gridwidth = 2; formPanel.add(emailField, gc);
        gc.gridwidth = 1;
        gc.gridx = 3; formPanel.add(new JLabel("Rule Type:"), gc);
        gc.gridx = 4; formPanel.add(typeCombo, gc);
        gc.gridx = 5; formPanel.add(thresholdField, gc);

        createBtn.setBackground(PRIMARY_ACCENT);
        createBtn.setForeground(Color.WHITE);
        gc.gridx = 6; formPanel.add(createBtn, gc);

        JPanel actionBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        actionBar.setOpaque(false);
        actionBar.add(toggleBtn);
        actionBar.add(deleteBtn);
        actionBar.add(checkBtn);
        actionBar.add(feedbackLabel);

        JPanel northPanel = new JPanel(new BorderLayout(6, 6));
        northPanel.setOpaque(false);
        northPanel.add(formPanel, BorderLayout.CENTER);
        northPanel.add(actionBar, BorderLayout.SOUTH);

        alertTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        alertTable.setRowHeight(24);
        alertTable.getTableHeader().setReorderingAllowed(false);
        JScrollPane tableScroll = new JScrollPane(alertTable);
        tableScroll.setBorder(BorderFactory.createTitledBorder("Saved Alerts (JDBC `price_alerts` Table)"));

        add(northPanel, BorderLayout.NORTH);
        add(tableScroll, BorderLayout.CENTER);
    }

    private void wireEvents() {
        createBtn.addActionListener(e -> handleCreate());
        toggleBtn.addActionListener(e -> handleToggle());
        deleteBtn.addActionListener(e -> handleDelete());
        checkBtn.addActionListener(e -> handleCheckNow());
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
        }
        loadAlerts();
    }

    private void loadAlerts() {
        List<AlertResponse> alerts = alertService.listPriceAlerts(DESKTOP_CLIENT_ID, null);
        alertTableModel.setRowCount(0);
        for (AlertResponse a : alerts) {
            String condition = AlertType.TARGET_FARE.code().equals(a.alertType())
                    ? "<= " + formatInr(a.targetFareInr())
                    : ">= " + a.percentDrop() + "% drop";
            alertTableModel.addRow(new Object[]{
                    a.alertId(),
                    a.routeCode(),
                    a.travelDate(),
                    condition,
                    formatInr(a.baselineFareInr()),
                    formatInr(a.lastObservedFareInr()),
                    a.customerEmail(),
                    a.isActive(),
                    a.notificationStatus()
            });
        }
    }

    private void handleCreate() {
        Object origObj = originCombo.getSelectedItem();
        Object destObj = destCombo.getSelectedItem();
        if (origObj == null || destObj == null) {
            JOptionPane.showMessageDialog(this, "No routes available in database.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        String origin = origObj.toString();
        String dest = destObj.toString();
        if (origin.equals(dest)) {
            JOptionPane.showMessageDialog(this, "Origin and destination must differ.", "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String email = emailField.getText().trim();
        if (!ValidationUtil.isValidEmail(email)) {
            JOptionPane.showMessageDialog(this, "Please enter a valid email address.", "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        LocalDate travelDate;
        try {
            travelDate = LocalDate.parse(dateField.getText().trim());
        } catch (DateTimeParseException ex) {
            JOptionPane.showMessageDialog(this, "Travel date must follow YYYY-MM-DD format.", "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        AlertType alertType = (AlertType) typeCombo.getSelectedItem();
        if (alertType == null) {
            alertType = AlertType.TARGET_FARE;
        }

        Integer targetFare = null;
        Double percentDrop = null;
        try {
            double val = Double.parseDouble(thresholdField.getText().trim());
            if (alertType == AlertType.TARGET_FARE) {
                if (val <= 0) {
                    throw new IllegalArgumentException("Target fare must be greater than 0.");
                }
                targetFare = (int) Math.round(val);
            } else {
                if (val <= 0 || val > 95) {
                    throw new IllegalArgumentException("Percentage drop must be between 1 and 95.");
                }
                percentDrop = val;
            }
        } catch (IllegalArgumentException ex) {
            JOptionPane.showMessageDialog(this, "Invalid threshold value: " + ex.getMessage(), "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        try {
            AlertResponse created = alertService.createPriceAlert(new CreateAlertRequest(
                    DESKTOP_CLIENT_ID, email, origin, dest, travelDate, alertType.code(), targetFare, percentDrop
            ));
            loadAlerts();
            feedbackLabel.setText("Created alert #" + created.alertId() + " for " + created.routeCode());
            feedbackLabel.setForeground(new Color(22, 101, 52));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Create Alert Failed", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleToggle() {
        int row = alertTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select an alert row in the table first.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        long alertId = ((Number) alertTableModel.getValueAt(row, 0)).longValue();
        boolean currentlyActive = Boolean.TRUE.equals(alertTableModel.getValueAt(row, 7));
        alertService.updateAlertStatus(alertId, DESKTOP_CLIENT_ID, !currentlyActive);
        loadAlerts();
        feedbackLabel.setText("Updated alert #" + alertId + " active=" + (!currentlyActive));
        feedbackLabel.setForeground(new Color(22, 101, 52));
    }

    private void handleDelete() {
        int row = alertTable.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Select an alert row to delete.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        long alertId = ((Number) alertTableModel.getValueAt(row, 0)).longValue();
        int confirm = JOptionPane.showConfirmDialog(this, "Delete alert #" + alertId + "?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        alertService.deletePriceAlert(alertId, DESKTOP_CLIENT_ID);
        loadAlerts();
        feedbackLabel.setText("Deleted alert #" + alertId);
        feedbackLabel.setForeground(new Color(180, 83, 9));
    }

    private void handleCheckNow() {
        checkBtn.setEnabled(false);
        feedbackLabel.setText("Evaluating active alerts against database fares...");
        new SwingWorker<AlertCheckSummaryResponse, Void>() {
            @Override
            protected AlertCheckSummaryResponse doInBackground() {
                return alertService.checkPriceAlerts();
            }

            @Override
            protected void done() {
                checkBtn.setEnabled(true);
                try {
                    AlertCheckSummaryResponse summary = get();
                    loadAlerts();
                    feedbackLabel.setText(String.format(
                            "Checked %d | Triggered %d | Sent %d | Failed %d | Duplicates %d",
                            summary.alertsChecked(), summary.triggered(), summary.notificationsSent(),
                            summary.notificationsFailed(), summary.duplicatesSkipped()
                    ));
                    feedbackLabel.setForeground(new Color(22, 101, 52));
                } catch (Exception ex) {
                    feedbackLabel.setText("Alert evaluation failed: " + ex.getMessage());
                    feedbackLabel.setForeground(Color.RED);
                }
            }
        }.execute();
    }
}
