package com.bharatair.gui;

import java.awt.Color;
import java.awt.Font;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Abstract base panel for all Swing screens, demonstrating inheritance and polymorphic refresh.
 */
public abstract class AbstractDashboardPanel extends JPanel {

    protected static final Color BG_LIGHT = new Color(246, 248, 252);
    protected static final Color CARD_BORDER = new Color(216, 222, 233);
    protected static final Color PRIMARY_ACCENT = new Color(55, 65, 194);
    protected static final Font TITLE_FONT = new Font("SansSerif", Font.BOLD, 15);
    protected static final Font VALUE_FONT = new Font("SansSerif", Font.BOLD, 18);

    protected AbstractDashboardPanel() {
        setBackground(BG_LIGHT);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
    }

    /**
     * Polymorphic reload hook invoked across all tabs when routes or datasets refresh.
     */
    public abstract void refreshData();

    protected static String formatInr(Number amount) {
        if (amount == null) {
            return "—";
        }
        return String.format(Locale.US, "₹%,d", Math.round(amount.doubleValue()));
    }

    protected static JPanel createKpiCard(String title, JLabel valueLabel, JLabel subtitleLabel) {
        JPanel card = new JPanel();
        card.setLayout(new javax.swing.BoxLayout(card, javax.swing.BoxLayout.Y_AXIS));
        card.setBackground(Color.WHITE);
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(CARD_BORDER, 1),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));
        JLabel titleLbl = new JLabel(title);
        titleLbl.setFont(new Font("SansSerif", Font.BOLD, 11));
        titleLbl.setForeground(new Color(100, 116, 139));
        valueLabel.setFont(VALUE_FONT);
        valueLabel.setForeground(new Color(15, 23, 42));
        subtitleLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        subtitleLabel.setForeground(new Color(71, 85, 105));
        card.add(titleLbl);
        card.add(valueLabel);
        card.add(subtitleLabel);
        return card;
    }
}
