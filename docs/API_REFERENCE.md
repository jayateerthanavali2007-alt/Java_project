# BharatAir Index REST API Reference

Base URL (default): `http://localhost:8000`  
Interactive OpenAPI / Swagger UI: `/swagger-ui.html` (redirected from `/docs`) · OpenAPI JSON: `/v3/api-docs`

All error responses use FastAPI-compatible JSON:

```json
{ "detail": "Error message" }
```

---

## Health & Docs

| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/` | Health check returning `{"message": "BharatAir Index Backend is running!"}` |
| `GET` | `/docs` | Redirects to `/swagger-ui.html` |

## Routes & Fares

| Method | Path | Query / Path Params | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/routes` | — | List all routes ordered by `origin_code`, `destination_code` |
| `GET` | `/api/routes/{routeCode}/fares` | `routeCode` (e.g. `BLR-DEL`) | Daily fare statistics and cheapest/highest flight highlights for a route |
| `GET` | `/api/fares/latest` | — | Latest departure date fares across all routes |
| `GET` | `/api/fares/search` | `origin`, `destination`, `departure_date` (all optional) | Filter daily fare records |
| `GET` | `/api/analytics/route-comparison` | — | Average fare, date record counts, and total flights per route |

## BharatAir Composite Index

| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/api/index` | 18-route weighted BharatAir Composite Index, daily change, freshness metadata, history, and route breakdown |
| `GET` | `/api/index/history` | Historical daily BharatAir Index series and freshness metadata |

## Recommendations & Cheapest Dates

| Method | Path | Params | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/routes/{routeCode}/recommendations` | `travel_date`, `current_fare` | Deal check and "Book Now or Wait" timing advice |
| `GET` | `/api/routes/{routeCode}/cheapest-dates` | `start_date`, `end_date`, `selected_date` | Cheapest travel dates and calendar breakdown in range |
| `GET` | `/api/routes/{routeCode}/alternatives` | `travel_date`, `current_fare` | Cheaper alternative dates and flights for the route |

## AI Travel Advisor

| Method | Path | Body | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/advisor/ask` | `AdvisorRequest` JSON (`question`, `origin`, `destination`, `travel_date`, `start_date`, `end_date`, `budget_inr`, `current_fare`) | Answers travel questions using Embedded H2 analytics, explained via Groq LLM if `GROQ_API_KEY` is configured or deterministic Java summary otherwise |

## Price Drop Alerts

| Method | Path | Params / Body | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/alerts` | `client_id` (required, 8–64 chars), `email` (optional) | List saved alerts and recent notification history for a browser client |
| `POST` | `/api/alerts` | `CreateAlertRequest` JSON (`client_id`, `customer_email`, `origin_code`, `destination_code`, `travel_date`, `alert_type`, `target_fare_inr`, `percent_drop`) | Create a new price alert (`201 Created`) |
| `PATCH` | `/api/alerts/{alertId}` | `UpdateAlertRequest` JSON (`client_id`, `is_active`) | Pause or activate an existing alert |
| `DELETE` | `/api/alerts/{alertId}` | `client_id` query param | Delete an alert owned by `client_id` (`200 OK` JSON confirmation) |
| `POST` | `/api/alerts/check` | — | Evaluate all active alerts against current database fares and send SMTP alerts when configured |

## Dataset Import (On Demand)

| Method | Path | Params | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/import/files` | — | List discovered `india_airfare_index_*.json` files |
| `POST` | `/api/import` | `file`, `batch_size` (default `500`), `limit`, `dry_run` (default `false`), `check_alerts` (default `false`) | Stream-validate and batch upsert dataset JSON files into Embedded H2 via JDBC |

## Python Pipeline Compatibility

| Method | Path | Description |
| :--- | :--- | :--- |
| `GET` | `/airfare-data` | Serves `india_airfare_index_2026-12-03.json` in `{"total_routes", "data"}` format for `python-pipeline/analytics` |
| `POST` | `/analytics/results` | Stores computed analytics JSON in memory and writes `bharatair_results.json` |
| `GET` | `/analytics/results` | Retrieves the latest stored analytics results payload |
