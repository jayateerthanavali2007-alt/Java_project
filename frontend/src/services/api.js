const DEFAULT_API_URL = 'http://localhost:8000';
const API_BASE_URL = (import.meta.env.VITE_API_URL || DEFAULT_API_URL).replace(/\/$/, '');
const DAYS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

const weekday = (date) => {
  const parsed = new Date(`${date}T00:00:00`);
  return Number.isNaN(parsed.getTime()) ? '—' : DAYS[parsed.getDay()];
};

async function apiRequest(path, options = {}) {
  const response = await fetch(`${API_BASE_URL}${path}`, options);
  if (!response.ok) {
    let detail = `HTTP ${response.status}`;
    try {
      const err = await response.json();
      if (err?.detail) detail = err.detail;
    } catch {
      // ignore non-JSON error body
    }
    throw new Error(detail);
  }
  return response.json();
}

const apiGet = (path) => apiRequest(path);

export function getClientId() {
  const key = 'bharatair_client_id';
  let existing = window.localStorage.getItem(key);
  if (!existing) {
    existing = (typeof crypto !== 'undefined' && crypto.randomUUID)
      ? crypto.randomUUID()
      : `client-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
    window.localStorage.setItem(key, existing);
  }
  return existing;
}

let cachedRoutesPromise = null;
const routeFaresCache = new Map();

export async function getAvailableRoutes() {
  if (!cachedRoutesPromise) {
    cachedRoutesPromise = apiGet('/api/routes').catch((err) => {
      cachedRoutesPromise = null;
      throw err;
    });
  }
  return cachedRoutesPromise;
}

export async function getAvailableAirports() {
  const routes = await getAvailableRoutes();
  const map = new Map();
  for (const route of routes) {
    map.set(route.origin_code, route.origin_airport || route.origin_code);
    map.set(route.destination_code, route.destination_airport || route.destination_code);
  }
  return [...map.entries()]
    .map(([code, name]) => ({ code, name }))
    .sort((a, b) => a.code.localeCompare(b.code));
}

async function getRouteBundle(origin, destination) {
  const routeCode = `${origin}-${destination}`.toUpperCase();
  if (!routeFaresCache.has(routeCode)) {
    const req = apiGet(`/api/routes/${encodeURIComponent(routeCode)}/fares`).catch((err) => {
      routeFaresCache.delete(routeCode);
      if (String(err.message).toLowerCase().includes('route not found')) {
        return null;
      }
      throw err;
    });
    routeFaresCache.set(routeCode, req);
  }
  return routeFaresCache.get(routeCode);
}

export async function getRouteHistory(origin, destination) {
  const bundle = await getRouteBundle(origin, destination);
  if (!bundle?.dates) return [];
  return bundle.dates.map(({ departure_date: date, stats }) => ({
    date,
    shortDate: date.slice(5),
    weekday: weekday(date),
    flight_count: Number(stats.flight_count || 0),
    mean_inr: Number(stats.mean_inr || 0),
    median_inr: Number(stats.median_inr || 0),
    mode_inr: Number(stats.mode_inr || 0),
    min_inr: Number(stats.min_inr || 0),
    max_inr: Number(stats.max_inr || 0),
    std_dev_inr: Number(stats.std_dev_inr || 0),
    variance_inr: Number(stats.variance_inr || 0),
    iqr_inr: Number(stats.iqr_inr || 0),
  }));
}

export async function getCheapestDay(origin, destination) {
  const history = await getRouteHistory(origin, destination);
  if (!history.length) return [];
  const groups = new Map();
  for (const row of history) {
    if (!row.flight_count || !row.mean_inr) continue;
    const day = row.weekday;
    if (!groups.has(day)) groups.set(day, { day, mean: 0, min: 0, count: 0, flights: 0 });
    const group = groups.get(day);
    group.mean += row.mean_inr;
    group.min += row.min_inr;
    group.count += 1;
    group.flights += row.flight_count;
  }
  return ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun']
    .filter((day) => groups.has(day))
    .map((day) => {
      const group = groups.get(day);
      return {
        day,
        avg_fare: Math.round(group.mean / group.count),
        min_fare: Math.round(group.min / group.count),
        sample_days: group.count,
        total_flights: group.flights,
      };
    });
}

export async function getCarbonData(origin, destination) {
  const bundle = await getRouteBundle(origin, destination);
  if (!bundle?.dates) return [];
  const highlights = [];
  for (const entry of bundle.dates) {
    for (const type of ['cheapest', 'highest']) {
      const flight = entry[`${type}_flight`];
      if (!flight) continue;
      highlights.push({
        id: `${entry.departure_date}-${type}-${flight.flight_number}`,
        departure_date: entry.departure_date,
        highlight_type: type,
        airline: flight.airline,
        flight_number: flight.flight_number,
        aircraft_model: flight.aircraft_model,
        from_airport: flight.from_airport,
        to_airport: flight.to_airport,
        fare_inr: Number(flight.fare_inr || 0),
        co2_kg: Number(flight.co2_kg || 0),
        duration_min: Number(flight.duration_min || 0),
        departure_time: flight.departure_time,
        arrival_time: flight.arrival_time,
      });
    }
  }
  return highlights;
}

export async function getSummary(origin, destination) {
  const bundle = await getRouteBundle(origin, destination);
  if (!bundle?.dates?.length) return null;
  const stats = await getRouteHistory(origin, destination);
  const validStats = stats.filter((row) => row.flight_count > 0 && row.mean_inr > 0);
  if (!validStats.length) return null;

  const highlights = await getCarbonData(origin, destination);
  const average = (key) => Math.round(validStats.reduce((sum, row) => sum + Number(row[key] || 0), 0) / validStats.length);
  const cheapest = highlights.filter((row) => row.highlight_type === 'cheapest').sort((a, b) => a.fare_inr - b.fare_inr)[0] || null;
  const highest = highlights.filter((row) => row.highlight_type === 'highest').sort((a, b) => b.fare_inr - a.fare_inr)[0] || null;

  return {
    route_code: bundle.route.route_code,
    origin_airport: bundle.route.origin_airport,
    destination_airport: bundle.route.destination_airport,
    days_covered: stats.length,
    date_range: `${stats[0].date} to ${stats[stats.length - 1].date}`,
    total_flights: stats.reduce((sum, row) => sum + Number(row.flight_count || 0), 0),
    mean_inr: average('mean_inr'),
    median_inr: average('median_inr'),
    mode_inr: average('mode_inr'),
    std_dev_inr: average('std_dev_inr'),
    variance_inr: average('variance_inr'),
    iqr_inr: average('iqr_inr'),
    min_inr: Math.min(...validStats.map((row) => Number(row.min_inr || Infinity))),
    max_inr: Math.max(...validStats.map((row) => Number(row.max_inr || 0))),
    cheapest_flight: cheapest,
    highest_flight: highest,
  };
}

export async function getRouteRecommendations(origin, destination, travelDate, currentFare) {
  const routeCode = `${origin}-${destination}`.toUpperCase();
  const params = new URLSearchParams();
  if (travelDate) params.set('travel_date', travelDate);
  if (currentFare !== '' && currentFare != null && Number(currentFare) > 0) {
    params.set('current_fare', String(Math.round(Number(currentFare))));
  }
  const query = params.toString() ? `?${params.toString()}` : '';
  try {
    return await apiGet(`/api/routes/${encodeURIComponent(routeCode)}/recommendations${query}`);
  } catch (err) {
    if (String(err.message).toLowerCase().includes('route not found')) {
      return null;
    }
    throw err;
  }
}

export async function getCheapestDates(origin, destination, startDate, endDate, selectedDate) {
  const routeCode = `${origin}-${destination}`.toUpperCase();
  const params = new URLSearchParams();
  if (startDate) params.set('start_date', startDate);
  if (endDate) params.set('end_date', endDate);
  if (selectedDate) params.set('selected_date', selectedDate);
  const query = params.toString() ? `?${params.toString()}` : '';
  try {
    return await apiGet(`/api/routes/${encodeURIComponent(routeCode)}/cheapest-dates${query}`);
  } catch (err) {
    if (String(err.message).toLowerCase().includes('route not found')) {
      return null;
    }
    throw err;
  }
}

export async function getFlightAlternatives(origin, destination, travelDate, currentFare) {
  const routeCode = `${origin}-${destination}`.toUpperCase();
  const params = new URLSearchParams();
  if (travelDate) params.set('travel_date', travelDate);
  if (currentFare !== '' && currentFare != null && Number(currentFare) > 0) {
    params.set('current_fare', String(Math.round(Number(currentFare))));
  }
  const query = params.toString() ? `?${params.toString()}` : '';
  try {
    return await apiGet(`/api/routes/${encodeURIComponent(routeCode)}/alternatives${query}`);
  } catch (err) {
    if (String(err.message).toLowerCase().includes('route not found')) {
      return null;
    }
    throw err;
  }
}

export const getApiBaseUrl = () => API_BASE_URL;

export async function getAirfareIndex() {
  return apiGet('/api/index');
}

export async function getAlerts(email = '') {
  const params = new URLSearchParams({ client_id: getClientId() });
  if (email.trim()) params.set('email', email.trim());
  return apiGet(`/api/alerts?${params.toString()}`);
}

export async function createAlert(payload) {
  return apiRequest('/api/alerts', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...payload, client_id: getClientId() }),
  });
}

export async function toggleAlert(alertId, isActive) {
  return apiRequest(`/api/alerts/${alertId}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ client_id: getClientId(), is_active: isActive }),
  });
}

export async function deleteAlert(alertId) {
  const params = new URLSearchParams({ client_id: getClientId() });
  return apiRequest(`/api/alerts/${alertId}?${params.toString()}`, { method: 'DELETE' });
}

export async function checkAlertsNow() {
  return apiRequest('/api/alerts/check', { method: 'POST' });
}

export async function askTravelAdvisor(payload) {
  return apiRequest('/api/advisor/ask', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
}