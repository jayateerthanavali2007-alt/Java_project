import csv
from pathlib import Path

from api_connection import fetch_airfare_data, send_analytics_results
from index_calculation import (
    BASE_DATE,
    calculate_bharatair_index,
    calculate_route_index,
)
from route_weights import calculate_route_weights
from statistical_analysis import (
    analyze_daily_market_statistics,
    analyze_route_statistics,
)

OUTPUT_DIR = Path(__file__).resolve().parent / "output"


def export_csv_reports(
    bharatair_index, daily_stats, weights, route_indices, route_stats
):
    OUTPUT_DIR.mkdir(parents=True, exist_ok=True)

    # 1. Overall BharatAir Index + Daily Market Stats CSV
    index_csv = OUTPUT_DIR / "bharatair_index.csv"
    with open(index_csv, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow([
            "date",
            "bharatair_index",
            "total_flights",
            "market_mean_inr",
            "market_median_inr",
            "market_mode_avg_inr",
            "market_std_dev_inr",
        ])
        for date, idx_val in bharatair_index.items():
            ds = daily_stats.get(date, {})
            writer.writerow([
                date,
                idx_val,
                ds.get("total_flights", 0),
                ds.get("market_mean_inr", ""),
                ds.get("market_median_inr", ""),
                ds.get("market_mode_avg_inr", ""),
                ds.get("market_std_dev_inr", ""),
            ])

    # 2. Route Weights CSV
    weights_csv = OUTPUT_DIR / "route_weights.csv"
    with open(weights_csv, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["route", "weight"])
        for route, weight in sorted(
            weights.items(), key=lambda x: x[1], reverse=True
        ):
            writer.writerow([route, round(weight, 6)])

    # 3. Route-Wise Daily Indices CSV
    route_indices_csv = OUTPUT_DIR / "route_indices.csv"
    with open(route_indices_csv, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["route", "date", "route_index"])
        for route in sorted(route_indices.keys()):
            for date, val in sorted(route_indices[route].items()):
                writer.writerow([route, date, val])

    # 4. Route-Wise Statistical Summary CSV
    route_stats_csv = OUTPUT_DIR / "route_statistics.csv"
    with open(route_stats_csv, "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow([
            "route",
            "total_flights",
            "avg_mean_inr",
            "avg_median_inr",
            "avg_mode_inr",
            "avg_variance_inr",
            "std_dev_inr",
            "fare_skew_inr",
        ])
        for route in sorted(route_stats.keys()):
            s = route_stats[route]
            writer.writerow([
                route,
                s["total_flights"],
                s["avg_mean_inr"],
                s["avg_median_inr"],
                s["avg_mode_inr"],
                s["avg_variance_inr"],
                s["std_dev_inr"],
                s["fare_skew_inr"],
            ])

    print(f"CSV reports exported to: {OUTPUT_DIR}")


def run_pipeline():
    print("Starting BharatAir Analytics Pipeline...\n")

    # 1. Fetch data from BharatAir backend API
    data = fetch_airfare_data()
    if not data:
        print("Pipeline aborted: Unable to fetch airfare data.")
        return

    # 2. Run calculations
    weights = calculate_route_weights(data, BASE_DATE)
    route_indices = calculate_route_index(data)
    bharatair_index = calculate_bharatair_index(route_indices, weights)
    route_stats = analyze_route_statistics(data)
    daily_stats = analyze_daily_market_statistics(data)

    # 3. Export CSV files
    export_csv_reports(
        bharatair_index, daily_stats, weights, route_indices, route_stats
    )

    # 4. Prepare payload and send back to BharatAir backend API
    payload = {
        "base_date": BASE_DATE,
        "total_routes_in_dataset": len(data),
        "active_base_routes": len(route_indices),
        "bharatair_index": bharatair_index,
        "daily_market_statistics": daily_stats,
        "route_weights": {k: round(v, 6) for k, v in weights.items()},
        "route_indices": route_indices,
        "route_statistics": route_stats,
    }

    send_analytics_results(payload)

    print("\nFINAL BHARATAIR INDEX SUMMARY")
    print("-" * 35)
    for date, val in bharatair_index.items():
        print(f"{date} : {val}")


if __name__ == "__main__":
    run_pipeline()