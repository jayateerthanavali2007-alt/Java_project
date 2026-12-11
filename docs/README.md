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
- [Rubric Architecture Map (OOP, Pure JDBC, H2 & Swing GUI)](RUBRIC_ARCHITECTURE.md)
- [API Reference](API_REFERENCE.md)
- [Python Pipeline Architecture](PYTHON_PIPELINE.md)
- [Cloud Deployment Guide (Vercel + Railway/Docker)](CLOUD_DEPLOYMENT.md)

## Quick Start

### 1. Database Modes (Embedded H2 Default Everywhere vs. Optional MySQL)

- **Default Mode (100% Pure-Java Embedded H2):** Works everywhere (local PC, Swing GUI, and Docker/Railway) with zero external database setup. On first startup, `DatabaseInitializer` creates `./data/bharatair_db` using H2 (`MODE=MySQL;AUTO_SERVER=TRUE`) and automatically seeds `routes`, `daily_fare_stats`, and `flight_highlights` from `datasets/` (or bundled classpath `datasets/` inside the JAR).
- **Optional MySQL Mode:** Set `DB_MODE=mysql` (or pass `--spring.profiles.active=mysql`) to connect via JDBC to a local or cloud MySQL 8 server instead. If initializing a fresh MySQL database, run:
  ```sql
  SOURCE database/bharatair_db.sql;
  SOURCE database/price_alerts_tables.sql;
  ```

### 2. Configure & Run the Java Backend & Swing Desktop GUI (`backend-java/`)

1. *(Optional)* Copy `backend-java/.env.example` to `backend-java/.env` (only needed if switching to `DB_MODE=mysql` or configuring `GROQ_API_KEY` / `SMTP_*`).
2. **Start the Web API server** (default port `8000`):
   ```bash
   cd backend-java
   java -jar target/bharatair-backend-2.0.0.jar
   ```
   - Health check: `GET http://localhost:8000/`
   - Swagger UI: `http://localhost:8000/swagger-ui.html` (or `/docs`)
3. **Or launch the Java Swing Desktop GUI**:
   ```bash
   cd backend-java
   java -jar target/bharatair-backend-2.0.0.jar --gui
   ```
   *(You can also run `com.bharatair.gui.BharatAirSwingApp` directly from your IDE.)*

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
