from api_connection import fetch_airfare_data
from route_weights import calculate_route_weights

BASE_DATE = "2026-12-03"


def calculate_route_index(data):
    results = {}

    for route, route_info in data.items():
        dates = route_info.get("dates", {})

        if BASE_DATE not in dates:
            continue

        base_stats = dates[BASE_DATE].get("stats", {})
        base_mean = base_stats.get("mean_inr")

        if not base_mean or base_mean <= 0:
            continue

        results[route] = {}

        for date, date_info in dates.items():
            stats = date_info.get("stats", {})
            current_mean = stats.get("mean_inr")

            if current_mean is None or current_mean <= 0:
                continue

            index = (current_mean / base_mean) * 100
            results[route][date] = round(index, 2)

    return results


def calculate_bharatair_index(route_indices, weights):
    date_weighted_sum = {}
    date_weight_total = {}

    for route, dates in route_indices.items():
        weight = weights.get(route, 0)
        if weight <= 0:
            continue

        for date, ri in dates.items():
            date_weighted_sum[date] = date_weighted_sum.get(date, 0) + (weight * ri)
            date_weight_total[date] = date_weight_total.get(date, 0) + weight

    bharatair_index = {}
    for date in sorted(date_weighted_sum.keys()):
        if date_weight_total[date] > 0:
            bharatair_index[date] = round(
                date_weighted_sum[date] / date_weight_total[date], 2
            )

    return bharatair_index


if __name__ == "__main__":
    data = fetch_airfare_data()
    weights = calculate_route_weights(data, BASE_DATE)
    route_indices = calculate_route_index(data)
    bharatair_index = calculate_bharatair_index(route_indices, weights)

    print("BHARATAIR INDEX")
    print("-" * 30)
    for date, value in bharatair_index.items():
        print(f"{date} : {value}")