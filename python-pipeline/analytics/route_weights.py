from api_connection import fetch_airfare_data


def calculate_route_weights(data, base_date):

    route_flights = {}

    for route, route_info in data.items():

        dates = route_info.get("dates", {})

        if base_date not in dates:
            continue

        stats = dates[base_date].get("stats", {})

        flight_count = stats.get("flight_count", 0)

        if flight_count > 0:
            route_flights[route] = flight_count

    total_flights = sum(route_flights.values())

    if total_flights == 0:
        print("No valid flight data found.")
        return {}

    weights = {}

    for route, flights in route_flights.items():
        weights[route] = flights / total_flights

    return weights


if __name__ == "__main__":

    data = fetch_airfare_data()

    if data:

        base_date = "2026-12-03"

        weights = calculate_route_weights(data, base_date)

        print("\nROUTE WEIGHTS")
        print("--------------------")

        for route, weight in weights.items():
            print(route, ":", round(weight, 4))

        print("\nTotal Weight:", round(sum(weights.values()), 4))