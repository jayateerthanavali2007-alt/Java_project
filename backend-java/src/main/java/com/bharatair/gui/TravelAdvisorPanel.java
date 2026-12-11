package com.bharatair.gui;

import com.bharatair.dto.AdvisorRequest;
import com.bharatair.dto.AdvisorResponse;
import com.bharatair.dto.FlightAlternativesResponse.FlightAlternativeItem;
import com.bharatair.service.TravelAdvisorService;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

/**
 * Screen 3: Travel Advisor powered by polymorphic explanation strategies and background {@link SwingWorker}.
 */
public class TravelAdvisorPanel extends AbstractDashboardPanel {

    private static final String[] PRESET_QUESTIONS = {
            "Should I book BLR to DEL now?",
            "Find the cheapest date in this range.",
            "Find a cheaper alternative within my budget."
    };

    private final TravelAdvisorService travelAdvisorService;

    private final JTextField originField = new JTextField("BLR", 4);
    private final JTextField destField = new JTextField("DEL", 4);
    private final JTextField dateField = new JTextField("2026-12-07", 9);
    private final JTextField budgetField = new JTextField("10000", 7);
    private final JTextField questionField = new JTextField(PRESET_QUESTIONS[0], 34);
    private final JButton askBtn = new JButton("Ask Advisor");
    private final JLabel metaLabel = new JLabel("Ask a question to query verified JDBC analytics.");

    private final JTextArea explanationArea = new JTextArea(6, 60);
    private final DefaultTableModel altModel = new DefaultTableModel(
            new String[]{"Option Type", "Airline & Flight", "Date", "Fare (₹)", "Savings (₹)"},
            0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable altTable = new JTable(altModel);

    public TravelAdvisorPanel(TravelAdvisorService travelAdvisorService) {
        this.travelAdvisorService = travelAdvisorService;
        initLayout();
        wireEvents();
    }

    private void initLayout() {
        setLayout(new BorderLayout(10, 10));

        JPanel presetRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        presetRow.setOpaque(false);
        presetRow.add(new JLabel("Quick Prompts:"));
        for (String q : PRESET_QUESTIONS) {
            JButton pill = new JButton(q);
            pill.addActionListener(e -> {
                questionField.setText(q);
                runAdvisorAsync();
            });
            presetRow.add(pill);
        }

        JPanel inputRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        inputRow.setBackground(Color.WHITE);
        inputRow.setBorder(BorderFactory.createLineBorder(CARD_BORDER, 1));
        inputRow.add(new JLabel("Origin:"));
        inputRow.add(originField);
        inputRow.add(new JLabel("Dest:"));
        inputRow.add(destField);
        inputRow.add(new JLabel("Date:"));
        inputRow.add(dateField);
        inputRow.add(new JLabel("Budget (₹):"));
        inputRow.add(budgetField);
        inputRow.add(new JLabel("Question:"));
        inputRow.add(questionField);
        askBtn.setBackground(PRIMARY_ACCENT);
        askBtn.setForeground(Color.WHITE);
        inputRow.add(askBtn);

        JPanel northPanel = new JPanel(new BorderLayout(6, 6));
        northPanel.setOpaque(false);
        northPanel.add(presetRow, BorderLayout.NORTH);
        northPanel.add(inputRow, BorderLayout.CENTER);
        northPanel.add(metaLabel, BorderLayout.SOUTH);

        explanationArea.setEditable(false);
        explanationArea.setLineWrap(true);
        explanationArea.setWrapStyleWord(true);
        explanationArea.setFont(new Font("SansSerif", Font.PLAIN, 13));
        explanationArea.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        JScrollPane answerScroll = new JScrollPane(explanationArea);
        answerScroll.setBorder(BorderFactory.createTitledBorder("Advisor Explanation"));

        altTable.setRowHeight(24);
        altTable.getTableHeader().setReorderingAllowed(false);
        JScrollPane altScroll = new JScrollPane(altTable);
        altScroll.setBorder(BorderFactory.createTitledBorder("Supporting Cheaper Alternatives"));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, answerScroll, altScroll);
        split.setResizeWeight(0.45);
        split.setBorder(null);

        add(northPanel, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    private void wireEvents() {
        askBtn.addActionListener(e -> runAdvisorAsync());
    }

    @Override
    public void refreshData() {
        // Triggered on demand when user submits a question
    }

    private void runAdvisorAsync() {
        String q = questionField.getText().trim();
        if (q.length() < 2) {
            JOptionPane.showMessageDialog(this, "Please enter a question (at least 2 characters).", "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String orig = originField.getText().trim().toUpperCase();
        String dest = destField.getText().trim().toUpperCase();
        if (orig.length() != 3 || dest.length() != 3) {
            JOptionPane.showMessageDialog(this, "Origin and destination must be 3-letter IATA codes.", "Validation Error", JOptionPane.WARNING_MESSAGE);
            return;
        }

        LocalDate travelDate = null;
        String dateText = dateField.getText().trim();
        if (!dateText.isEmpty()) {
            try {
                travelDate = LocalDate.parse(dateText);
            } catch (DateTimeParseException ex) {
                JOptionPane.showMessageDialog(this, "Date must be YYYY-MM-DD (or leave blank).", "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
        }

        Integer budget = null;
        String budgetText = budgetField.getText().trim();
        if (!budgetText.isEmpty()) {
            try {
                int parsed = Integer.parseInt(budgetText);
                if (parsed <= 0) {
                    throw new NumberFormatException();
                }
                budget = parsed;
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(this, "Budget must be a positive integer.", "Validation Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
        }

        AdvisorRequest req = new AdvisorRequest(q, orig, dest, travelDate, null, null, budget, null);
        askBtn.setEnabled(false);
        metaLabel.setText("Analyzing database records...");

        new SwingWorker<AdvisorResponse, Void>() {
            @Override
            protected AdvisorResponse doInBackground() {
                return travelAdvisorService.askTravelAdvisor(req);
            }

            @Override
            protected void done() {
                askBtn.setEnabled(true);
                try {
                    AdvisorResponse res = get();
                    explanationArea.setText(res.explanation());
                    explanationArea.setCaretPosition(0);
                    metaLabel.setText(String.format(
                            "Route: %s | Deal: %s | Action: %s | Mode: %s",
                            res.resolvedRoute(),
                            res.recommendationSummary().dealRecommendation(),
                            res.recommendationSummary().bookRecommendation(),
                            res.aiUsed() ? res.aiProvider() : res.explanationMode()
                    ));
                    altModel.setRowCount(0);
                    if (res.supportingData() != null && res.supportingData().alternatives() != null) {
                        for (FlightAlternativeItem item : res.supportingData().alternatives()) {
                            altModel.addRow(new Object[]{
                                    item.alternativeType(),
                                    item.airline() + " · " + item.flightNumber(),
                                    item.travelDate() + " (" + item.weekday() + ")",
                                    formatInr(item.fareInr()),
                                    formatInr(item.potentialSavingsInr()) + " (" + item.potentialSavingsPct() + "%)"
                            });
                        }
                    }
                } catch (Exception ex) {
                    metaLabel.setText("Advisor error: " + ex.getMessage());
                }
            }
        }.execute();
    }
}
