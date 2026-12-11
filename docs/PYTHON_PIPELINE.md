# Python Pipeline Architecture & Retained Components

During the migration from Python FastAPI to Spring Boot (`backend-java/`), web serving, H2 database ingestion via JDBC, recommendations, alerts, and the AI travel advisor were moved to Java. Two Python sub-pipelines remain in `python-pipeline/` by design.

## 1. Retained Components

### Google Flights HTTP/2 Scraper (`python-pipeline/scraper/`)
- **Entry script**: `python-pipeline/scraper/WebScraper.py`
- **Why retained in Python**: Uses `curl_cffi` (with `httpx[http2]` fallback) for browser TLS/HTTP2 fingerprint impersonation, pure-Python protobuf (`tfs`) encoding, and Google Flights `AF_initDataCallback` (`ds:1`) payload parsing.
- **Output**: Writes formatted `india_airfare_index_YYYY-MM-DD.json` datasets and updates `dead_routes_cache.json`.
- See `python-pipeline/scraper/README.md` for CLI options (`--probe`, `--days`, `--concurrency`, `--proxy-file`, `--refresh-cache`).

### Offline CSV Analytics Pipeline (`python-pipeline/analytics/`)
- **Scripts**: `main.py`, `api_connection.py`, `route_weights.py`, `index_calculation.py`, `statistical_analysis.py`
- **Why retained in Python**: Provides standalone CSV report generation (`bharatair_index.csv`, `route_weights.csv`, `route_indices.csv`, `route_statistics.csv` in `python-pipeline/analytics/output/`) and persists `data/bharatair_results.json`.
- **Java Backend Integration**: `PipelineCompatController` + `PipelineCompatService` expose `GET /airfare-data` and `POST /analytics/results` on port `8000` so `python main.py` runs unchanged against the Java backend.

## 2. Functionality Replaced by `backend-java/`

| Legacy Python Component | Java Replacement |
| :--- | :--- |
| FastAPI web server & endpoints | Spring Boot controllers in `com.bharatair.controller` |
| JSON-to-database importer (`import_json.py`) | `DatasetImportService`, `ImportRepository`, `ImportController`, `DatasetImportRunner` (`--import`) |
| Alert evaluator (`check_alerts.py`) | `AlertService`, `AlertScheduler`, `EmailNotificationService`, `AlertController` |
| Index & recommendation engine (`analytics.py`) | `AirfareIndexService`, `RecommendationService`, `StatsMathUtil` |
| AI Travel Advisor (`advisor.py`) | `TravelAdvisorService`, `GroqClientService`, `RouteParserUtil` |
| Legacy `backend_2` compatibility service | `PipelineCompatService`, `PipelineCompatController` |
