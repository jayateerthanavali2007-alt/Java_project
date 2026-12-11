package com.bharatair.gui;

import com.bharatair.dto.RouteFaresResponse.DailyFareBundle;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JPanel;

/**
 * Custom Swing chart component painting Min, Mean, and Max fare curves using {@link Graphics2D}.
 */
public class FareTrendChartPanel extends JPanel {

    private List<DailyFareBundle> bundles = List.of();
    private String routeTitle = "";

    public FareTrendChartPanel() {
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(780, 210));
        setBorder(BorderFactory.createTitledBorder("Daily Fare Trend (Min / Mean / Max INR)"));
    }

    public void setChartData(String routeTitle, List<DailyFareBundle> bundles) {
        this.routeTitle = routeTitle == null ? "" : routeTitle;
        this.bundles = bundles == null ? List.of() : bundles;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        try {
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();
            int padLeft = 65;
            int padRight = 25;
            int padTop = 32;
            int padBottom = 35;

            if (bundles.isEmpty()) {
                g2.setColor(Color.GRAY);
                g2.drawString("Select a route to view daily fare trend.", padLeft, h / 2);
                return;
            }

            double minVal = Double.MAX_VALUE;
            double maxVal = 0.0;
            for (DailyFareBundle b : bundles) {
                if (b.stats().minInr() != null && b.stats().minInr() > 0) {
                    minVal = Math.min(minVal, b.stats().minInr());
                }
                if (b.stats().maxInr() != null) {
                    maxVal = Math.max(maxVal, b.stats().maxInr());
                }
                if (b.stats().meanInr() != null) {
                    maxVal = Math.max(maxVal, b.stats().meanInr());
                }
            }
            if (minVal == Double.MAX_VALUE || maxVal <= minVal) {
                minVal = 0;
                maxVal = Math.max(1000, maxVal);
            }

            int plotW = Math.max(50, w - padLeft - padRight);
            int plotH = Math.max(50, h - padTop - padBottom);

            g2.setColor(new Color(235, 240, 248));
            for (int i = 0; i <= 4; i++) {
                int y = padTop + (i * plotH) / 4;
                g2.drawLine(padLeft, y, padLeft + plotW, y);
                double labelVal = maxVal - ((maxVal - minVal) * i / 4.0);
                g2.setColor(new Color(100, 116, 139));
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                g2.drawString("₹" + Math.round(labelVal), 8, y + 4);
                g2.setColor(new Color(235, 240, 248));
            }

            int n = bundles.size();
            int[] xs = new int[n];
            int[] minYs = new int[n];
            int[] meanYs = new int[n];
            int[] maxYs = new int[n];

            for (int i = 0; i < n; i++) {
                DailyFareBundle b = bundles.get(i);
                xs[i] = n == 1 ? padLeft + plotW / 2 : padLeft + (i * plotW) / (n - 1);
                minYs[i] = mapY(b.stats().minInr(), minVal, maxVal, padTop, plotH);
                meanYs[i] = mapY(b.stats().meanInr(), minVal, maxVal, padTop, plotH);
                maxYs[i] = mapY(b.stats().maxInr(), minVal, maxVal, padTop, plotH);

                g2.setColor(new Color(71, 85, 105));
                g2.setFont(new Font("SansSerif", Font.PLAIN, 10));
                String dateLabel = b.departureDate().toString().substring(5);
                g2.drawString(dateLabel, xs[i] - 14, padTop + plotH + 16);
            }

            drawSeries(g2, xs, maxYs, new Color(239, 68, 68), 1.6f);
            drawSeries(g2, xs, meanYs, new Color(79, 70, 229), 2.4f);
            drawSeries(g2, xs, minYs, new Color(16, 185, 129), 2.0f);

            g2.setFont(new Font("SansSerif", Font.BOLD, 11));
            g2.setColor(new Color(15, 23, 42));
            g2.drawString(routeTitle, padLeft, 20);
            drawLegend(g2, w - 245, 20);
        } finally {
            g2.dispose();
        }
    }

    private static int mapY(Double val, double minVal, double maxVal, int padTop, int plotH) {
        double safe = val != null && val > 0 ? val : minVal;
        double ratio = (safe - minVal) / (maxVal - minVal);
        return (int) Math.round(padTop + plotH - (ratio * plotH));
    }

    private static void drawSeries(Graphics2D g2, int[] xs, int[] ys, Color color, float stroke) {
        g2.setColor(color);
        g2.setStroke(new BasicStroke(stroke));
        for (int i = 0; i < xs.length - 1; i++) {
            g2.drawLine(xs[i], ys[i], xs[i + 1], ys[i + 1]);
        }
        for (int i = 0; i < xs.length; i++) {
            g2.fillOval(xs[i] - 3, ys[i] - 3, 6, 6);
        }
    }

    private static void drawLegend(Graphics2D g2, int x, int y) {
        g2.setFont(new Font("SansSerif", Font.PLAIN, 11));
        g2.setColor(new Color(239, 68, 68));
        g2.drawString("● Max", x, y);
        g2.setColor(new Color(79, 70, 229));
        g2.drawString("● Mean", x + 58, y);
        g2.setColor(new Color(16, 185, 129));
        g2.drawString("● Min", x + 122, y);
    }
}
