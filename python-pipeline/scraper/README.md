# India Domestic Airfare Index Scraper

An asynchronous Python scraper that collects real-time **direct (non-stop) Economy** flight fares across **28 major Indian cities (756 directed routes)** from Google Flights over a rolling **7-day window (IST)**.

Built for the India Domestic Airfare Index data pipeline, the script queries Google Flights directly over HTTP/2 without headless browser overhead and outputs a single formatted JSON file containing daily fare statistics, cheapest/highest fare listings, airport names, aircraft models, schedules, and CO2 emissions.

---

## Key Features

- **Zero-Browser HTTP/2 Extraction:** Encodes Google Flights URL-safe Base64 protobuf (`tfs`) query parameters in pure Python and parses the server-rendered `AF_initDataCallback` (`ds:1`) payload directly.
- **Strict Non-Stop & Domestic Filtering:** Enforces `max_stops = 0` at the query level and verifies single-leg origin/destination pairs during parsing so connecting flights are excluded from direct route metrics.
- **Airline-Agnostic Price Discovery:** Evaluates all listed carriers dynamically on every date to capture the true cheapest and highest-priced flights without hardcoding airlines.
- **Two-Stage Dead-Route Pruning & Cache:** Probes Day 0 and Day +2 before scraping the full 7-day window. City pairs with zero direct service on both probe days are skipped and cached in `dead_routes_cache.json` (7-day TTL) to speed up subsequent runs.
- **Daily Statistical Aggregations:** Computes `flight_count`, `mean_inr`, `median_inr`, `mode_inr`, `std_dev_inr`, `variance_inr`, `iqr_inr`, `min_inr`, and `max_inr` per route per day.
- **Atomic Single-File JSON Output:** Writes all active routes into one pretty-printed JSON file (`indent=2`) via atomic temp-file replacement.

---

## Covered Cities & Airports (28 Cities / 756 Routes)

Every city is paired against all other 27 cities ($28 \times 27 = 756$ directed routes):

| IATA | City | Airport Name | IATA | City | Airport Name |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `DEL` | Delhi | Indira Gandhi International Airport | `TRV` | Thiruvananthapuram | Thiruvananthapuram International Airport |
| `BOM` | Mumbai | Chhatrapati Shivaji Maharaj International Airport | `PAT` | Patna | Jay Prakash Narayan International Airport |
| `BLR` | Bengaluru | Kempegowda International Airport | `VNS` | Varanasi | Lal Bahadur Shastri International Airport |
| `HYD` | Hyderabad | Rajiv Gandhi International Airport | `IDR` | Indore | Devi Ahilya Bai Holkar Airport |
| `MAA` | Chennai | Chennai International Airport | `IXC` | Chandigarh | Shaheed Bhagat Singh International Airport |
| `CCU` | Kolkata | Netaji Subhas Chandra Bose International Airport | `CCJ` | Kozhikode | Calicut International Airport |
| `AMD` | Ahmedabad | Sardar Vallabhbhai Patel International Airport | `IXB` | Bagdogra | Bagdogra International Airport |
| `COK` | Kochi | Cochin International Airport | `CJB` | Coimbatore | Coimbatore International Airport |
| `PNQ` | Pune | Pune International Airport | `SXR` | Srinagar | Sheikh ul-Alam International Airport |
| `GAU` | Guwahati | Lokpriya Gopinath Bordoloi International Airport | `NAG` | Nagpur | Dr. Babasaheb Ambedkar International Airport |
| `GOI` | Goa | Dabolim Airport *(configurable to `GOX`)* | `VTZ` | Visakhapatnam | Visakhapatnam International Airport |
| `LKO` | Lucknow | Chaudhary Charan Singh International Airport | `ATQ` | Amritsar | Sri Guru Ram Dass Jee International Airport |
| `JAI` | Jaipur | Jaipur International Airport | `RPR` | Raipur | Swami Vivekananda Airport |
| `BBI` | Bhubaneswar | Biju Patnaik International Airport | `IXR` | Ranchi | Birsa Munda Airport |

---

## Requirements & Installation

- **Python 3.9+** (uses `zoneinfo` and standard type annotations)
- **`curl_cffi`** (recommended for browser TLS/HTTP2 fingerprint impersonation) or **`httpx[http2]`** (automatic fallback)

```bash
pip install curl_cffi
# Optional fallback if curl_cffi is unavailable on your platform:
pip install "httpx[http2]"
```

---

## Usage

Run commands from inside the `python-pipeline/scraper/` directory (or prefix the script path with `python-pipeline/scraper/` from the repository root):

### 1. Probe a Single Route
Verify connectivity, live INR pricing, and schema parsing on a single route for today (IST):

```bash
python WebScraper.py --probe DEL BOM
```

To inspect the raw `ds:1` JSON array returned by Google Flights:

```bash
python WebScraper.py --probe DEL BOM --dump-raw
```

### 2. Run the Full 756-Route / 7-Day Scrape

```bash
# Default run (7 days starting today IST, 8 concurrent workers)
python WebScraper.py

# Custom output filename and concurrency
python WebScraper.py --concurrency 10 --output india_airfare_index.json

# Ignore dead_routes_cache.json and re-probe all 756 routes
python WebScraper.py --refresh-cache

# Run with rotating HTTP/HTTPS proxies
python WebScraper.py --concurrency 20 --proxy-file proxies.txt
```

### CLI Options

| Flag | Default | Description |
| :--- | :--- | :--- |
| `--days` | `7` | Number of consecutive days to scrape starting today (`Asia/Kolkata`). |
| `--concurrency` | `8` | Maximum concurrent HTTP/2 requests. |
| `--output` | `india_airfare_index_YYYY-MM-DD.json` | Destination path for the single formatted JSON file. |
| `--proxy-file` | `None` | Path to a newline-delimited list of proxy URLs (`#` comments supported). |
| `--refresh-cache` | `False` | Bypass `dead_routes_cache.json` and re-check all 756 routes. |
| `--probe ORIG DEST` | `None` | Test a single origin-destination pair for today and print JSON to stdout. |
| `--dump-raw` | `False` | Save the raw `ds:1` payload to `raw_ds1_<ORIG>_<DEST>_<DATE>.json` during `--probe`. |

---

## Output JSON Schema

Each active route is keyed by `<ORIGIN>-<DESTINATION>` and contains all 7 compulsory dates in chronological order. If an active route has no direct flights scheduled on a specific day of the week, that date is preserved with `"flight_count": 0` and `null` flight objects.

```json
{
  "DEL-BOM": {
    "origin": "DEL",
    "from_airport": "Indira Gandhi International Airport",
    "destination": "BOM",
    "to_airport": "Chhatrapati Shivaji Maharaj International Airport",
    "dates": {
      "2026-12-04": {
        "stats": {
          "flight_count": 42,
          "mean_inr": 6412.5,
          "median_inr": 6199.0,
          "mode_inr": 5899,
          "std_dev_inr": 1284.3,
          "variance_inr": 1649426.5,
          "iqr_inr": 1450.0,
          "min_inr": 4899,
          "max_inr": 11250
        },
        "cheapest_flight": {
          "airline": "IndiGo",
          "flight_number": "6E 2041",
          "aircraft_model": "Airbus A320neo",
          "from_airport": "Indira Gandhi International Airport",
          "to_airport": "Chhatrapati Shivaji Maharaj International Airport",
          "fare_inr": 4899,
          "co2_kg": 118,
          "departure_time": "2026-12-04T22:15",
          "arrival_time": "2026-12-05T00:25",
          "duration_min": 130
        },
        "highest_flight": {
          "airline": "Air India",
          "flight_number": "AI 805",
          "aircraft_model": "Boeing 787-8",
          "from_airport": "Indira Gandhi International Airport",
          "to_airport": "Chhatrapati Shivaji Maharaj International Airport",
          "fare_inr": 11250,
          "co2_kg": 162,
          "departure_time": "2026-12-04T19:00",
          "arrival_time": "2026-12-04T21:15",
          "duration_min": 135
        }
      }
    }
  }
}
```

---

## Configuration & Operational Notes

- **Switching Goa Airports (`GOI` vs `GOX`):** `GOA_AIRPORT` defaults to `"GOI"` (Dabolim Airport). To track Manohar International Airport instead, change `GOA_AIRPORT = "GOX"` at the top of `WebScraper.py` and run once with `--refresh-cache`.
- **Dead-Route Cache (`dead_routes_cache.json`):** Automatically created in the current working directory after each run. Entries expire after 7 days (`cache_ttl_days = 7`) so newly launched regional routes are periodically rediscovered.
- **Rate Limits & Proxies:** When scraping from a single IP without proxies, keep `--concurrency` between `6` and `8` to avoid HTTP `429` or `/sorry/index` throttling. For scheduled daily production runs, pass a rotating proxy file via `--proxy-file` (`http://user:pass@host:port`, one per line) and increase `--concurrency` to `16–24`.
