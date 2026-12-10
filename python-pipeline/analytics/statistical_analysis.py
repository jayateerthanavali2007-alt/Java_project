import math
from statistics import mean, median
from api_connection import fetch_airfare_data


def analyze_route_statistics(data):
    """Computes summary statistics and price volatility for each route across all dates."""
    route_stats = {}

    for route, route_info in data.items():
        dates = route_info.get("dates", {})

        means, medians, modes, variances, flights = [], [], [], [], []

        for date_info in dates.values():
            stats = date_info.get("stats", {})
            m = stats.get("mean_inr")
            med = stats.get("median_inr")
            mod = stats.get("mode_inr")
            var = stats.get("variance_inr")
            fc = stats.get("flight_count", 0)

            if m and m > 0:
                means.append(m)
            if med and med > 0:
                medians.append(med)
            if mod and mod > 0:
                modes.append(mod)
            if var is not None and var >= 0:
                variances.append(var)
            if fc > 0:
                flights.append(fc)

        if not means:
            continue

        avg_mean = round(mean(means), 2)
        avg_median = round(mean(medians), 2) if medians else None
        avg_mode = round(mean(modes), 2) if modes else None
        avg_variance = round(mean(variances), 2) if variances else 0.0
        avg_std_dev = round(math.sqrt(avg_variance), 2)
        fare_skew = round(avg_mean - avg_median, 2) if avg_median else 0.0

        route_stats[route] = {
            "total_flights": sum(flights),
            "avg_mean_inr": avg_mean,
            "avg_median_inr": avg_median,
            "avg_mode_inr": avg_mode,
            "avg_variance_inr": avg_variance,
            "std_dev_inr": avg_std_dev,
            "fare_skew_inr": fare_skew,  # Positive skew = high outliers pulling mean up
        }

    return route_stats


def analyze_daily_market_statistics(data):
    """Computes market-wide mean, median, mode average, and volatility for each date."""
    daily_buckets = {}

    for route_info in data.values():
        for date, date_info in route_info.get("dates", {}).items():
            stats = date_info.get("stats", {})
            m = stats.get("mean_inr")
            med = stats.get("median_inr")
            mod = stats.get("mode_inr")
            var = stats.get("variance_inr")
            fc = stats.get("flight_count", 0)

            if not m or m <= 0:
                continue

            if date not in daily_buckets:
                daily_buckets[date] = {
                    "means": [],
                    "medians": [],
                    "modes": [],
                    "variances": [],
                    "flights": 0,
                }

            daily_buckets[date]["means"].append(m)
            if med and med > 0:
                daily_buckets[date]["medians"].append(med)
            if mod and mod > 0:
                daily_buckets[date]["modes"].append(mod)
            if var is not None and var >= 0:
                daily_buckets[date]["variances"].append(var)
            daily_buckets[date]["flights"] += fc

    daily_summary = {}
    for date in sorted(daily_buckets.keys()):
        b = daily_buckets[date]
        avg_var = round(mean(b["variances"]), 2) if b["variances"] else 0.0
        daily_summary[date] = {
            "total_flights": b["flights"],
            "market_mean_inr": round(mean(b["means"]), 2),
            "market_median_inr": round(median(b["medians"]), 2) if b["medians"] else None,
            "market_mode_avg_inr": round(mean(b["modes"]), 2) if b["modes"] else None,
            "market_std_dev_inr": round(math.sqrt(avg_var), 2),
        }

    return daily_summary


if __name__ == "__main__":
    data = fetch_airfare_data()
    route_stats = analyze_route_statistics(data)
    daily_stats = analyze_daily_market_statistics(data)

    print("DAILY MARKET STATISTICS")
    print("-" * 65)
    for date, s in daily_stats.items():
        print(
            f"{date} | Flights: {s['total_flights']} | "
            f"Mean: ₹{s['market_mean_inr']} | Median: ₹{s['market_median_inr']} | "
            f"StdDev: ₹{s['market_std_dev_inr']}"
        )

    print("\nTOP 5 MOST VOLATILE ROUTES (Highest Fare Std Dev)")
    print("-" * 65)
    top_volatile = sorted(
        route_stats.items(), key=lambda x: x[1]["std_dev_inr"], reverse=True
    )[:5]
    for route, s in top_volatile:
        print(
            f"{route} | Mean: ₹{s['avg_mean_inr']} | Median: ₹{s['avg_median_inr']} | "
            f"Mode: ₹{s['avg_mode_inr']} | StdDev: ₹{s['std_dev_inr']}"
        )