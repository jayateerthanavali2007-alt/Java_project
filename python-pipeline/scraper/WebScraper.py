from __future__ import annotations

import argparse
import asyncio
import base64
import json
import math
import os
import random
import re
import statistics
import sys
import time
from collections import Counter
from datetime import datetime, timedelta
from pathlib import Path
from typing import Any
from zoneinfo import ZoneInfo

try:
    from curl_cffi.requests import AsyncSession
    USE_CURL_CFFI = True
except ImportError:
    import httpx
    USE_CURL_CFFI = False

GOA_AIRPORT = "GOI"

CITIES: dict[str, str] = {
    "DEL": "Delhi",
    "BOM": "Mumbai",
    "BLR": "Bengaluru",
    "HYD": "Hyderabad",
    "MAA": "Chennai",
    "CCU": "Kolkata",
    "AMD": "Ahmedabad",
    "COK": "Kochi",
    "PNQ": "Pune",
    "GAU": "Guwahati",
    GOA_AIRPORT: "Goa",
    "LKO": "Lucknow",
    "JAI": "Jaipur",
    "BBI": "Bhubaneswar",
    "TRV": "Thiruvananthapuram",
    "PAT": "Patna",
    "VNS": "Varanasi",
    "IDR": "Indore",
    "IXC": "Chandigarh",
    "CCJ": "Kozhikode",
    "IXB": "Bagdogra",
    "CJB": "Coimbatore",
    "SXR": "Srinagar",
    "NAG": "Nagpur",
    "VTZ": "Visakhapatnam",
    "ATQ": "Amritsar",
    "RPR": "Raipur",
    "IXR": "Ranchi",
}

AIRPORTS: dict[str, str] = {
    "DEL": "Indira Gandhi International Airport",
    "BOM": "Chhatrapati Shivaji Maharaj International Airport",
    "BLR": "Kempegowda International Airport",
    "HYD": "Rajiv Gandhi International Airport",
    "MAA": "Chennai International Airport",
    "CCU": "Netaji Subhas Chandra Bose International Airport",
    "AMD": "Sardar Vallabhbhai Patel International Airport",
    "COK": "Cochin International Airport",
    "PNQ": "Pune International Airport",
    "GAU": "Lokpriya Gopinath Bordoloi International Airport",
    GOA_AIRPORT: "Dabolim Airport" if GOA_AIRPORT == "GOI" else "Manohar International Airport",
    "LKO": "Chaudhary Charan Singh International Airport",
    "JAI": "Jaipur International Airport",
    "BBI": "Biju Patnaik International Airport",
    "TRV": "Thiruvananthapuram International Airport",
    "PAT": "Jay Prakash Narayan International Airport",
    "VNS": "Lal Bahadur Shastri International Airport",
    "IDR": "Devi Ahilya Bai Holkar Airport",
    "IXC": "Shaheed Bhagat Singh International Airport",
    "CCJ": "Calicut International Airport",
    "IXB": "Bagdogra International Airport",
    "CJB": "Coimbatore International Airport",
    "SXR": "Sheikh ul-Alam International Airport",
    "NAG": "Dr. Babasaheb Ambedkar International Airport",
    "VTZ": "Visakhapatnam International Airport",
    "ATQ": "Sri Guru Ram Dass Jee International Airport",
    "RPR": "Swami Vivekananda Airport",
    "IXR": "Birsa Munda Airport",
}

assert len(CITIES) == 28, f"Expected 28 cities, got {len(CITIES)}"

IST = ZoneInfo("Asia/Kolkata")
GOOGLE_FLIGHTS_URL = "https://www.google.com/travel/flights/search"
CONSENT_COOKIE = "SOCS=CAESHAgBEhJnd3NfMjAyMzA4MTAtMF9SQzIaAmVuIAEaBgiAo_CmBg"
DS1_REGEX = re.compile(
    r"AF_initDataCallback\(\{key:\s*'ds:1'.*?data:(\[.*?\]),\s*sideChannel:\s*\{\}\}\);",
    re.DOTALL,
)


def _encode_varint(value: int) -> bytes:
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            out.append(byte | 0x80)
        else:
            out.append(byte)
            return bytes(out)


def _pb_varint(field_num: int, value: int) -> bytes:
    return _encode_varint((field_num << 3) | 0) + _encode_varint(value)


def _pb_bytes(field_num: int, payload: bytes | str) -> bytes:
    raw = payload.encode("utf-8") if isinstance(payload, str) else payload
    return _encode_varint((field_num << 3) | 2) + _encode_varint(len(raw)) + raw


def build_tfs_param(origin: str, destination: str, travel_date: str) -> str:
    orig_msg = _pb_varint(1, 1) + _pb_bytes(2, origin)
    dest_msg = _pb_varint(1, 1) + _pb_bytes(2, destination)

    leg_msg = (
        _pb_bytes(2, travel_date)
        + _pb_varint(5, 0)
        + _pb_bytes(13, orig_msg)
        + _pb_bytes(14, dest_msg)
    )

    root_msg = (
        _pb_varint(1, 28)
        + _pb_varint(2, 2)
        + _pb_bytes(3, leg_msg)
        + _pb_varint(8, 1)
        + _pb_varint(9, 1)
        + _pb_varint(14, 1)
        + _pb_varint(19, 2)
    )
    return base64.urlsafe_b64encode(root_msg).decode("ascii").rstrip("=")


def build_search_url(origin: str, destination: str, travel_date: str) -> str:
    tfs = build_tfs_param(origin, destination, travel_date)
    return f"{GOOGLE_FLIGHTS_URL}?tfs={tfs}&hl=en&gl=in&curr=INR"


def _safe_get(obj: Any, *indices: int, default: Any = None) -> Any:
    cur = obj
    for idx in indices:
        if isinstance(cur, (list, tuple)) and -len(cur) <= idx < len(cur):
            cur = cur[idx]
        else:
            return default
    return cur if cur is not None else default


def _format_iso_dt(date_arr: Any, time_arr: Any, fallback_date: str) -> str | None:
    if isinstance(date_arr, list) and len(date_arr) >= 3:
        y, m, d = date_arr[0], date_arr[1], date_arr[2]
        date_str = f"{int(y):04d}-{int(m):02d}-{int(d):02d}"
    else:
        date_str = fallback_date

    if isinstance(time_arr, list) and len(time_arr) >= 1 and time_arr[0] is not None:
        hour = int(time_arr[0])
        minute = int(time_arr[1]) if len(time_arr) >= 2 and time_arr[1] is not None else 0
        return f"{date_str}T{hour:02d}:{minute:02d}"
    return None


def _extract_co2_kg(itinerary: list[Any]) -> int | None:
    emissions_block = _safe_get(itinerary, 22)
    if isinstance(emissions_block, list):
        raw_val = _safe_get(emissions_block, 7)
        if isinstance(raw_val, (int, float)) and raw_val > 0:
            return int(round(raw_val / 1000.0)) if raw_val > 1000 else int(round(raw_val))
    return None


def parse_ds1_direct_flights(
    html: str,
    origin: str,
    destination: str,
    travel_date: str,
    dump_raw_path: Path | None = None,
) -> list[dict[str, Any]]:
    match = DS1_REGEX.search(html)
    if not match:
        return []

    try:
        data = json.loads(match.group(1))
    except json.JSONDecodeError:
        return []

    if dump_raw_path is not None:
        dump_raw_path.write_text(json.dumps(data, indent=2), encoding="utf-8")

    buckets: list[Any] = []
    for bucket_idx in (2, 3):
        bucket = _safe_get(data, bucket_idx, 0)
        if isinstance(bucket, list):
            buckets.extend(bucket)

    flights: list[dict[str, Any]] = []
    seen_keys: set[tuple[Any, ...]] = set()

    for entry in buckets:
        if not isinstance(entry, list) or len(entry) < 2:
            continue

        itinerary = entry[0]
        pricing = entry[1]
        if not isinstance(itinerary, list):
            continue

        legs = _safe_get(itinerary, 2)
        if not isinstance(legs, list) or len(legs) != 1:
            continue

        leg = legs[0]
        if not isinstance(leg, list):
            continue

        leg_origin = _safe_get(leg, 3)
        leg_dest = _safe_get(leg, 6)
        if leg_origin != origin or leg_dest != destination:
            continue

        fare = _safe_get(pricing, 0, 1)
        if not isinstance(fare, (int, float)) or fare <= 0:
            continue
        fare_inr = int(round(fare))

        carrier_info = _safe_get(leg, 22)
        carrier_code = str(_safe_get(carrier_info, 0, default="")).strip()
        flight_digits = str(_safe_get(carrier_info, 1, default="")).strip()
        airline_name = str(_safe_get(carrier_info, 3, default="")).strip()

        if not airline_name:
            airline_list = _safe_get(itinerary, 1)
            if isinstance(airline_list, list) and airline_list:
                airline_name = str(airline_list[0]).strip()
            else:
                airline_name = carrier_code or "Unknown"

        flight_number = f"{carrier_code} {flight_digits}".strip() if (carrier_code or flight_digits) else "Unknown"
        aircraft_model = str(_safe_get(leg, 17, default="Unknown")).strip() or "Unknown"

        dep_time = _format_iso_dt(_safe_get(leg, 20), _safe_get(leg, 8), travel_date)
        arr_time = _format_iso_dt(_safe_get(leg, 21), _safe_get(leg, 10), travel_date)

        duration_raw = _safe_get(leg, 11) or _safe_get(itinerary, 9)
        duration_min = int(duration_raw) if isinstance(duration_raw, (int, float)) else None
        co2_kg = _extract_co2_kg(itinerary)

        dedup_key = (flight_number, dep_time, fare_inr)
        if dedup_key in seen_keys:
            continue
        seen_keys.add(dedup_key)

        flights.append({
            "airline": airline_name,
            "flight_number": flight_number,
            "aircraft_model": aircraft_model,
            "from_airport": AIRPORTS.get(origin, "Unknown"),
            "to_airport": AIRPORTS.get(destination, "Unknown"),
            "fare_inr": fare_inr,
            "co2_kg": co2_kg,
            "departure_time": dep_time,
            "arrival_time": arr_time,
            "duration_min": duration_min,
        })

    return flights


def _percentile_linear(sorted_vals: list[int], pct: float) -> float:
    n = len(sorted_vals)
    if n == 0:
        return 0.0
    if n == 1:
        return float(sorted_vals[0])
    pos = (pct / 100.0) * (n - 1)
    lo = math.floor(pos)
    hi = math.ceil(pos)
    if lo == hi:
        return float(sorted_vals[lo])
    weight = pos - lo
    return sorted_vals[lo] * (1.0 - weight) + sorted_vals[hi] * weight


def compute_day_record(flights: list[dict[str, Any]]) -> dict[str, Any]:
    if not flights:
        return {
            "stats": {
                "flight_count": 0,
                "mean_inr": None,
                "median_inr": None,
                "mode_inr": None,
                "std_dev_inr": None,
                "variance_inr": None,
                "iqr_inr": None,
                "min_inr": None,
                "max_inr": None,
            },
            "cheapest_flight": None,
            "highest_flight": None,
        }

    fares = sorted(f["fare_inr"] for f in flights)
    n = len(fares)

    counts = Counter(fares)
    max_freq = max(counts.values())
    mode_inr = min(val for val, freq in counts.items() if freq == max_freq)

    mean_inr = round(statistics.mean(fares), 2)
    median_inr = round(statistics.median(fares), 2)
    if n >= 2:
        variance_inr = round(statistics.variance(fares), 2)
        std_dev_inr = round(statistics.stdev(fares), 2)
        q1 = _percentile_linear(fares, 25.0)
        q3 = _percentile_linear(fares, 75.0)
        iqr_inr = round(q3 - q1, 2)
    else:
        variance_inr = 0.0
        std_dev_inr = 0.0
        iqr_inr = 0.0

    cheapest = min(
        flights,
        key=lambda f: (f["fare_inr"], f["duration_min"] if f["duration_min"] is not None else 10**9),
    )
    highest = max(
        flights,
        key=lambda f: (f["fare_inr"], -(f["duration_min"] if f["duration_min"] is not None else 0)),
    )

    return {
        "stats": {
            "flight_count": n,
            "mean_inr": mean_inr,
            "median_inr": median_inr,
            "mode_inr": mode_inr,
            "std_dev_inr": std_dev_inr,
            "variance_inr": variance_inr,
            "iqr_inr": iqr_inr,
            "min_inr": fares[0],
            "max_inr": fares[-1],
        },
        "cheapest_flight": cheapest,
        "highest_flight": highest,
    }


class GoogleFlightsIndexScraper:
    def __init__(
        self,
        concurrency: int = 8,
        min_delay: float = 0.15,
        max_delay: float = 0.45,
        max_retries: int = 3,
        proxies: list[str] | None = None,
        cache_path: Path = Path("dead_routes_cache.json"),
        cache_ttl_days: int = 7,
        refresh_cache: bool = False,
    ) -> None:
        self.semaphore = asyncio.Semaphore(concurrency)
        self.min_delay = min_delay
        self.max_delay = max_delay
        self.max_retries = max_retries
        self.proxies = proxies or []
        self._proxy_idx = 0
        self.cache_path = cache_path
        self.cache_ttl_days = cache_ttl_days
        self.dead_routes: dict[str, str] = {} if refresh_cache else self._load_dead_cache()
        self.request_count = 0
        self.failed_requests = 0

    def _next_proxy(self) -> str | None:
        if not self.proxies:
            return None
        proxy = self.proxies[self._proxy_idx % len(self.proxies)]
        self._proxy_idx += 1
        return proxy

    def _load_dead_cache(self) -> dict[str, str]:
        if not self.cache_path.exists():
            return {}
        try:
            raw = json.loads(self.cache_path.read_text(encoding="utf-8"))
        except Exception:
            return {}
        cutoff = (datetime.now(IST) - timedelta(days=self.cache_ttl_days)).date().isoformat()
        return {route: ts for route, ts in raw.items() if ts >= cutoff}

    def save_dead_cache(self) -> None:
        tmp = self.cache_path.with_suffix(".tmp")
        tmp.write_text(json.dumps(self.dead_routes, indent=2, sort_keys=True), encoding="utf-8")
        tmp.replace(self.cache_path)

    async def fetch_route_date(
        self,
        session: Any,
        origin: str,
        destination: str,
        travel_date: str,
        dump_raw_path: Path | None = None,
    ) -> list[dict[str, Any]]:
        url = build_search_url(origin, destination, travel_date)
        headers = {
            "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
            "Accept-Language": "en-IN,en;q=0.9",
            "Cookie": CONSENT_COOKIE,
            "Referer": "https://www.google.com/travel/flights",
        }

        for attempt in range(1, self.max_retries + 1):
            proxy = self._next_proxy()
            async with self.semaphore:
                await asyncio.sleep(random.uniform(self.min_delay, self.max_delay))
                self.request_count += 1
                try:
                    if USE_CURL_CFFI:
                        kwargs: dict[str, Any] = {"headers": headers, "timeout": 25}
                        if proxy:
                            kwargs["proxies"] = {"http": proxy, "https": proxy}
                        resp = await session.get(url, **kwargs)
                        status_code = resp.status_code
                        html = resp.text
                    else:
                        if proxy:
                            async with httpx.AsyncClient(
                                http2=True, proxy=proxy, follow_redirects=True, timeout=25
                            ) as pclient:
                                resp = await pclient.get(url, headers=headers)
                        else:
                            resp = await session.get(url, headers=headers, timeout=25)
                        status_code = resp.status_code
                        html = resp.text

                    if status_code == 200 and "AF_initDataCallback" in html:
                        return parse_ds1_direct_flights(
                            html, origin, destination, travel_date, dump_raw_path=dump_raw_path
                        )

                    if status_code in (429, 500, 502, 503, 504) or "sorry/index" in html:
                        backoff = (2 ** attempt) + random.uniform(0.5, 2.0)
                        await asyncio.sleep(backoff)
                        continue

                    return []
                except Exception:
                    if attempt == self.max_retries:
                        self.failed_requests += 1
                        return []
                    await asyncio.sleep((2 ** attempt) + random.uniform(0.3, 1.0))

        self.failed_requests += 1
        return []

    async def scrape_route(
        self,
        session: Any,
        origin: str,
        destination: str,
        dates: list[str],
    ) -> tuple[str, dict[str, Any] | None]:
        route_key = f"{origin}-{destination}"
        if route_key in self.dead_routes:
            return route_key, None

        day0_flights = await self.fetch_route_date(session, origin, destination, dates[0])
        collected: dict[str, list[dict[str, Any]]] = {dates[0]: day0_flights}

        if not day0_flights and len(dates) > 2:
            day2_flights = await self.fetch_route_date(session, origin, destination, dates[2])
            collected[dates[2]] = day2_flights
            if not day2_flights:
                self.dead_routes[route_key] = dates[0]
                return route_key, None

        remaining_dates = [d for d in dates if d not in collected]
        tasks = [self.fetch_route_date(session, origin, destination, d) for d in remaining_dates]
        results = await asyncio.gather(*tasks)
        for d, fls in zip(remaining_dates, results):
            collected[d] = fls

        if not any(collected.values()):
            self.dead_routes[route_key] = dates[0]
            return route_key, None

        dates_payload = {d: compute_day_record(collected[d]) for d in dates}
        return route_key, {
            "origin": origin,
            "from_airport": AIRPORTS[origin],
            "destination": destination,
            "to_airport": AIRPORTS[destination],
            "dates": dates_payload,
        }

    async def run_all(self, dates: list[str], routes: list[tuple[str, str]]) -> dict[str, Any]:
        started = time.perf_counter()
        output: dict[str, Any] = {}
        completed = 0
        active_count = 0
        total_routes = len(routes)

        if USE_CURL_CFFI:
            session_ctx = AsyncSession(impersonate="chrome")
        else:
            session_ctx = httpx.AsyncClient(
                http2=True,
                follow_redirects=True,
                headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36"},
            )

        async with session_ctx as session:
            wave_size = 28
            for i in range(0, total_routes, wave_size):
                wave = routes[i : i + wave_size]
                wave_results = await asyncio.gather(
                    *(self.scrape_route(session, o, d, dates) for o, d in wave)
                )
                for route_key, payload in wave_results:
                    completed += 1
                    if payload is not None:
                        output[route_key] = payload
                        active_count += 1

                elapsed = time.perf_counter() - started
                print(
                    f"[{completed:>3}/{total_routes}] active={active_count} "
                    f"dead_cached={len(self.dead_routes)} reqs={self.request_count} "
                    f"errs={self.failed_requests} elapsed={elapsed:.1f}s",
                    flush=True,
                )

        self.save_dead_cache()
        return output


def load_proxies(proxy_file: str | None) -> list[str]:
    if not proxy_file:
        return []
    path = Path(proxy_file)
    if not path.exists():
        raise FileNotFoundError(f"Proxy file not found: {proxy_file}")
    return [line.strip() for line in path.read_text(encoding="utf-8").splitlines() if line.strip() and not line.startswith("#")]


def write_single_pretty_json(data: dict[str, Any], output_path: Path) -> None:
    tmp_path = output_path.with_suffix(".json.tmp")
    with tmp_path.open("w", encoding="utf-8") as fh:
        json.dump(data, fh, indent=2, ensure_ascii=False)
        fh.write("\n")
    os.replace(tmp_path, output_path)


async def run_probe(origin: str, destination: str, travel_date: str, dump_raw: bool) -> None:
    scraper = GoogleFlightsIndexScraper(concurrency=1, min_delay=0.0, max_delay=0.0)
    dump_path = Path(f"raw_ds1_{origin}_{destination}_{travel_date}.json") if dump_raw else None

    session_ctx = (
        AsyncSession(impersonate="chrome")
        if USE_CURL_CFFI
        else httpx.AsyncClient(http2=True, follow_redirects=True)
    )
    async with session_ctx as session:
        flights = await scraper.fetch_route_date(
            session, origin.upper(), destination.upper(), travel_date, dump_raw_path=dump_path
        )

    record = {
        f"{origin.upper()}-{destination.upper()}": {
            "origin": origin.upper(),
            "from_airport": AIRPORTS.get(origin.upper(), "Unknown"),
            "destination": destination.upper(),
            "to_airport": AIRPORTS.get(destination.upper(), "Unknown"),
            "dates": {travel_date: compute_day_record(flights)},
        }
    }
    print(json.dumps(record, indent=2, ensure_ascii=False))


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Scrape 7 days of India domestic direct flights across 28 cities (756 routes)."
    )
    parser.add_argument("--days", type=int, default=7, help="Days to scrape starting today IST (default: 7)")
    parser.add_argument("--concurrency", type=int, default=8, help="Concurrent HTTP/2 workers (default: 8)")
    parser.add_argument("--proxy-file", type=str, default=None, help="Optional newline-delimited proxy URLs")
    parser.add_argument("--output", type=str, default=None, help="Output JSON file path")
    parser.add_argument("--refresh-cache", action="store_true", help="Ignore dead-route cache and re-probe all 756 routes")
    parser.add_argument("--probe", nargs=2, metavar=("ORIG", "DEST"), help="Test one route for today (e.g., --probe DEL BOM)")
    parser.add_argument("--dump-raw", action="store_true", help="With --probe, dump raw ds:1 JSON for schema inspection")
    args = parser.parse_args()

    today_ist = datetime.now(IST).date()
    dates = [(today_ist + timedelta(days=offset)).isoformat() for offset in range(args.days)]

    if args.probe:
        asyncio.run(run_probe(args.probe[0], args.probe[1], dates[0], args.dump_raw))
        return

    codes = list(CITIES.keys())
    all_routes = [(o, d) for o in codes for d in codes if o != d]
    assert len(all_routes) == 756

    proxies = load_proxies(args.proxy_file)
    output_path = Path(args.output or f"india_airfare_index_{today_ist.isoformat()}.json")

    print(
        f"Starting India Domestic Airfare Scraper | engine={'curl_cffi' if USE_CURL_CFFI else 'httpx'} "
        f"| cities={len(codes)} | routes={len(all_routes)} | dates={dates[0]}..{dates[-1]} "
        f"| concurrency={args.concurrency} | proxies={len(proxies)}",
        flush=True,
    )

    scraper = GoogleFlightsIndexScraper(
        concurrency=args.concurrency,
        proxies=proxies,
        refresh_cache=args.refresh_cache,
    )
    results = asyncio.run(scraper.run_all(dates, all_routes))
    write_single_pretty_json(results, output_path)
    print(f"Done. Wrote {len(results)} active routes to {output_path.resolve()}")


if __name__ == "__main__":
    main()
