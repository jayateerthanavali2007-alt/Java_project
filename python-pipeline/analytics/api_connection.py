import json
import requests
from urllib.request import urlopen
from urllib.error import HTTPError, URLError

API_URL = "http://127.0.0.1:8000/airfare-data"


def fetch_airfare_data():
    try:
        with urlopen(API_URL, timeout=20) as response:
            response_data = json.loads(
                response.read().decode("utf-8")
            )

        airfare_data = response_data["data"]

        print("Successfully connected to BharatAir API!")

        return airfare_data

    except HTTPError as error:
        print("HTTP Error:", error.code)

    except URLError as error:
        print("Connection Error:", error.reason)

    except (KeyError, json.JSONDecodeError) as error:
        print("Invalid API response:", error)

    return None


if __name__ == "__main__":

    print("Connecting to BharatAir Backend...")

    data = fetch_airfare_data()

    if data:
        print("\nTotal Routes:", len(data))

        first_route = next(iter(data))

        print("\nSample Route:", first_route)

        route_info = data[first_route]

        print("\nRoute Information:")
        print(route_info)

    else:
        print("Unable to retrieve airfare data.")

def send_analytics_results(payload):
    """Sends computed BharatAir Index and statistical results back to the BharatAir backend API."""
    url = "http://127.0.0.1:8000/analytics/results"
    try:
        response = requests.post(url, json=payload, timeout=15)
        response.raise_for_status()
        print("Successfully sent analytics results to BharatAir API!")
        return response.json()
    except requests.exceptions.RequestException as e:
        print(f"Failed to send analytics results: {e}")
        return None