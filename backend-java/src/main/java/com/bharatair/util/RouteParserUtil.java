package com.bharatair.util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Natural-language route and currency amount parser ported from backend/advisor.py.
 */
public final class RouteParserUtil {

    private static final Map<String, String> CITY_TO_IATA = new LinkedHashMap<>();

    static {
        CITY_TO_IATA.put("delhi", "DEL");
        CITY_TO_IATA.put("new delhi", "DEL");
        CITY_TO_IATA.put("mumbai", "BOM");
        CITY_TO_IATA.put("bombay", "BOM");
        CITY_TO_IATA.put("bengaluru", "BLR");
        CITY_TO_IATA.put("bangalore", "BLR");
        CITY_TO_IATA.put("hyderabad", "HYD");
        CITY_TO_IATA.put("chennai", "MAA");
        CITY_TO_IATA.put("kolkata", "CCU");
        CITY_TO_IATA.put("ahmedabad", "AMD");
        CITY_TO_IATA.put("kochi", "COK");
        CITY_TO_IATA.put("pune", "PNQ");
        CITY_TO_IATA.put("guwahati", "GAU");
        CITY_TO_IATA.put("goa", "GOI");
        CITY_TO_IATA.put("lucknow", "LKO");
        CITY_TO_IATA.put("jaipur", "JAI");
        CITY_TO_IATA.put("bhubaneswar", "BBI");
        CITY_TO_IATA.put("thiruvananthapuram", "TRV");
        CITY_TO_IATA.put("patna", "PAT");
        CITY_TO_IATA.put("varanasi", "VNS");
        CITY_TO_IATA.put("indore", "IDR");
        CITY_TO_IATA.put("chandigarh", "IXC");
        CITY_TO_IATA.put("kozhikode", "CCJ");
        CITY_TO_IATA.put("bagdogra", "IXB");
        CITY_TO_IATA.put("coimbatore", "CJB");
        CITY_TO_IATA.put("srinagar", "SXR");
        CITY_TO_IATA.put("nagpur", "NAG");
        CITY_TO_IATA.put("visakhapatnam", "VTZ");
        CITY_TO_IATA.put("amritsar", "ATQ");
        CITY_TO_IATA.put("raipur", "RPR");
        CITY_TO_IATA.put("ranchi", "IXR");
    }

    private static final Pattern ROUTE_PAIR_RE =
            Pattern.compile("\\b([A-Z]{3})\\s*(?:-|to|→)\\s*([A-Z]{3})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FARE_AMOUNT_RE =
            Pattern.compile("(?:₹|rs\\.?|inr)\\s*([0-9][0-9,]{2,6})", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUDGET_AMOUNT_RE =
            Pattern.compile("\\b(?:budget|under|below|within)\\s*(?:₹|rs\\.?|inr)?\\s*([0-9][0-9,]{2,6})", Pattern.CASE_INSENSITIVE);

    private RouteParserUtil() {
    }

    public record RoutePair(String origin, String destination) {
        public String routeCode() {
            return origin + "-" + destination;
        }
    }

    private record CityHit(int position, String code) {
    }

    public static RoutePair extractRoute(String question, String defaultOrigin, String defaultDestination) {
        if (question != null) {
            Matcher pairMatch = ROUTE_PAIR_RE.matcher(question);
            if (pairMatch.find()) {
                String orig = pairMatch.group(1).toUpperCase(Locale.ROOT);
                String dest = pairMatch.group(2).toUpperCase(Locale.ROOT);
                if (!orig.equals(dest)) {
                    return new RoutePair(orig, dest);
                }
            }

            String qLower = question.toLowerCase(Locale.ROOT);
            List<CityHit> hits = new ArrayList<>();
            for (Map.Entry<String, String> entry : CITY_TO_IATA.entrySet()) {
                int idx = qLower.indexOf(entry.getKey());
                if (idx != -1) {
                    hits.add(new CityHit(idx, entry.getValue()));
                }
            }
            hits.sort(Comparator.comparingInt(CityHit::position));

            List<String> orderedCodes = new ArrayList<>();
            for (CityHit hit : hits) {
                if (!orderedCodes.contains(hit.code())) {
                    orderedCodes.add(hit.code());
                }
            }
            if (orderedCodes.size() >= 2) {
                return new RoutePair(orderedCodes.get(0), orderedCodes.get(1));
            }
        }

        return new RoutePair(
                defaultOrigin.toUpperCase(Locale.ROOT),
                defaultDestination.toUpperCase(Locale.ROOT)
        );
    }

    public static Integer extractAmount(String question) {
        if (question == null || question.isBlank()) {
            return null;
        }
        for (Pattern pattern : List.of(BUDGET_AMOUNT_RE, FARE_AMOUNT_RE)) {
            Matcher matcher = pattern.matcher(question);
            if (matcher.find()) {
                try {
                    int val = Integer.parseInt(matcher.group(1).replace(",", ""));
                    if (val > 0) {
                        return val;
                    }
                } catch (NumberFormatException ignored) {
                    // continue checking next pattern
                }
            }
        }
        return null;
    }
}
