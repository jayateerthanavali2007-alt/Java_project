package com.bharatair.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly typed configuration properties bound from application.properties and environment variables.
 */
@ConfigurationProperties(prefix = "bharatair")
public class AppProperties {

    private final Cors cors = new Cors();
    private final Database database = new Database();
    private final Alerts alerts = new Alerts();
    private final Smtp smtp = new Smtp();
    private final Groq groq = new Groq();
    private final Datasets datasets = new Datasets();
    private final Analytics analytics = new Analytics();

    public Cors getCors() {
        return cors;
    }

    public Database getDatabase() {
        return database;
    }

    public Alerts getAlerts() {
        return alerts;
    }

    public Smtp getSmtp() {
        return smtp;
    }

    public Groq getGroq() {
        return groq;
    }

    public Datasets getDatasets() {
        return datasets;
    }

    public Analytics getAnalytics() {
        return analytics;
    }

    public static class Cors {
        private List<String> allowedOrigins = List.of("http://localhost:5173", "http://127.0.0.1:5173");

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class Alerts {
        private final Scheduler scheduler = new Scheduler();
        private boolean ensureTablesOnStartup = true;

        public Scheduler getScheduler() {
            return scheduler;
        }

        public boolean isEnsureTablesOnStartup() {
            return ensureTablesOnStartup;
        }

        public void setEnsureTablesOnStartup(boolean ensureTablesOnStartup) {
            this.ensureTablesOnStartup = ensureTablesOnStartup;
        }

        public static class Scheduler {
            private boolean enabled = false;
            private int intervalMinutes = 60;

            public boolean isEnabled() {
                return enabled;
            }

            public void setEnabled(boolean enabled) {
                this.enabled = enabled;
            }

            public int getIntervalMinutes() {
                return intervalMinutes;
            }

            public void setIntervalMinutes(int intervalMinutes) {
                this.intervalMinutes = Math.max(5, intervalMinutes);
            }
        }
    }

    public static class Smtp {
        private String host = "";
        private int port = 587;
        private String user = "";
        private String password = "";
        private String from = "";

        public String getHost() {
            return host;
        }

        public void setHost(String host) {
            this.host = host == null ? "" : host.trim();
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

        public String getUser() {
            return user;
        }

        public void setUser(String user) {
            this.user = user == null ? "" : user.trim();
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password == null ? "" : password.trim();
        }

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from == null ? "" : from.trim();
        }
    }

    public static class Groq {
        private String apiKey = "";
        private String model = "llama-3.1-8b-instant";
        private String apiUrl = "https://api.groq.com/openai/v1/chat/completions";

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey == null ? "" : apiKey.trim();
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model == null || model.isBlank() ? "llama-3.1-8b-instant" : model.trim();
        }

        public String getApiUrl() {
            return apiUrl;
        }

        public void setApiUrl(String apiUrl) {
            this.apiUrl = apiUrl == null ? "" : apiUrl.trim();
        }
    }

    public static class Datasets {
        private String dir = "../datasets";

        public String getDir() {
            return dir;
        }

        public void setDir(String dir) {
            this.dir = dir == null ? "../datasets" : dir.trim();
        }
    }

    public static class Analytics {
        private String resultsFile = "../python-pipeline/analytics/data/bharatair_results.json";

        public String getResultsFile() {
            return resultsFile;
        }

        public void setResultsFile(String resultsFile) {
            this.resultsFile = resultsFile == null ? "" : resultsFile.trim();
        }
    }

    public static class Database {
        private boolean seedIfEmpty = true;

        public boolean isSeedIfEmpty() {
            return seedIfEmpty;
        }

        public void setSeedIfEmpty(boolean seedIfEmpty) {
            this.seedIfEmpty = seedIfEmpty;
        }
    }
}
