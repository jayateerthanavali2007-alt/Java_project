# BharatAir Index (SIH26056) — Project Documentation

BharatAir Index is an Indian domestic economy airfare intelligence platform combining a **Java 21 / Spring Boot 3** REST API, a **React + Vite** dashboard, **MySQL** storage, scraped airfare JSON datasets, and a **Python** data scraping and CSV analytics pipeline.

## Repository Structure

```text
Java_Project/
├── backend-java/         # Spring Boot 3.4.3 / Java 21 REST API & analytics backend
├── frontend/             # React 18 + Vite 6 dashboard
├── database/             # MySQL schema definitions (core tables + price alerts)
├── datasets/             # Scraped airfare JSON datasets and dead_routes_cache.json
├── python-pipeline/      # Retained Google Flights scraper & offline CSV analytics pipeline
│   ├── scraper/          # Async HTTP/2 scraper (WebScraper.py)
│   └── analytics/        # Index/statistics CSV generator & backend compat client
└── docs/                 # Project, API, pipeline, and cloud deployment documentation
```

Additional guides:
- [API Reference](API_REFERENCE.md)
- [Python Pipeline Architecture](PYTHON_PIPELINE.md)
- [Cloud Deployment Guide (Vercel + Railway/Docker)](CLOUD_DEPLOYMENT.md)

## Quick Start

### 1. Database Setup (MySQL 8)

Run the SQL scripts in `database/` in order:

```sql
SOURCE database/bharatair_db.sql;
SOURCE database/price_alerts_tables.sql;
```

- `bharatair_db.sql` creates `routes`, `daily_fare_stats`, and `flight_highlights`.
- `price_alerts_tables.sql` creates `price_alerts` and `alert_notifications`.
- On startup, `DatabaseInitializer` also ensures alert tables exist safely (`CREATE TABLE IF NOT EXISTS`) when `bharatair.alerts.ensure-tables-on-startup=true`.

### 2. Configure & Run the Java Backend (`backend-java/`)

1. Copy `backend-java/.env.example` to `backend-java/.env` and set your MySQL credentials (`MYSQLHOST`, `MYSQLPORT`, `MYSQLUSER`, `MYSQLPASSWORD`, `MYSQLDATABASE`) and optional `SMTP_*` / `GROQ_API_KEY` values.
2. Start the Spring Boot API server (default port `8000`):

```bash
cd backend-java
mvn spring-boot:run
```

- Health check: `GET http://localhost:8000/`
- Swagger UI: `http://localhost:8000/swagger-ui.html` (or `/docs`)

### 3. Importing Datasets (On Demand)

Datasets are **never** imported automatically on normal application startup. Trigger imports explicitly using either:

- **CLI mode** (runs the import without starting Tomcat and exits when done):
  ```bash
  cd backend-java
  mvn spring-boot:run -Dspring-boot.run.arguments="--import"
  # Optional flags: --dry-run, --limit=10, --batch-size=500, --file=india_airfare_index_2026-12-03.json
  ```
- **REST API** (while the backend is running):
  ```bash
  curl -X POST "http://localhost:8000/api/import?file=india_airfare_index_2026-12-03.json"
  ```

### 4. Frontend (`frontend/`)

1. Optionally copy `frontend/.env.example` to `frontend/.env` (`VITE_API_URL=http://localhost:8000`).
2. Install dependencies and start the Vite dev server:

```bash
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`.
