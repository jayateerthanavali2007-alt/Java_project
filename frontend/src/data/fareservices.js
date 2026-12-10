import rawData from './bharatair12Days.json';

const AIRPORT_NAMES = {
  BLR: 'Bengaluru (BLR)', DEL: 'New Delhi (DEL)', BOM: 'Mumbai (BOM)',
  CCU: 'Kolkata (CCU)', HYD: 'Hyderabad (HYD)', MAA: 'Chennai (MAA)',
  AMD: 'Ahmedabad (AMD)', GOI: 'Goa (GOI)', PNQ: 'Pune (PNQ)',
  COK: 'Kochi (COK)', JAI: 'Jaipur (JAI)', LKO: 'Lucknow (LKO)'
};

const num = (value, fallback = 0) => {
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : fallback;
};
const dateOnly = (value) => value ? String(value).slice(0, 10) : '';

function calculateStats(values) {
  const sorted = values.map((v) => num(v, NaN)).filter(Number.isFinite).sort((a, b) => a - b);
  if (!sorted.length) return null;
  const count = sorted.length;
  const mean = sorted.reduce((sum, value) => sum + value, 0) / count;
  const median = count % 2
    ? sorted[Math.floor(count / 2)]
    : (sorted[count / 2 - 1] + sorted[count / 2]) / 2;
  const frequencies = new Map();
  let mode = sorted[0];
  let maxFrequency = 0;
  for (const value of sorted) {
    const key = Math.round(value);
    const frequency = (frequencies.get(key) || 0) + 1;
    frequencies.set(key, frequency);
    if (frequency > maxFrequency) {
      maxFrequency = frequency;
      mode = key;
    }
  }
  const variance = sorted.reduce((sum, value) => sum + (value - mean) ** 2, 0) / count;
  const q1 = sorted[Math.floor((count - 1) * 0.25)];
  const q3 = sorted[Math.floor((count - 1) * 0.75)];
  const round = (value) => Number(value.toFixed(2));
  return {
    count, mean: round(mean), median: round(median), mode: round(mode),
    min: round(sorted[0]), max: round(sorted[count - 1]),
    std_dev: round(Math.sqrt(variance)), variance: round(variance),
    iqr: round(q3 - q1)
  };
}

function fromFlatRecords(rows) {
  const routeMap = new Map();
  const grouped = new Map();
  let routeId = 1;
  for (const row of rows) {
    const origin = String(row.origin_code || row.origin || row.from || row.source || row.from_code || row.route_code?.split('-')[0] || '').toUpperCase().slice(0, 3);
    const destination = String(row.destination_code || row.destination || row.to || row.to_code || row.route_code?.split('-')[1] || '').toUpperCase().slice(0, 3);
    if (origin.length !== 3 || destination.length !== 3) continue;
    const code = `${origin}-${destination}`;
    if (!routeMap.has(code)) {
      routeMap.set(code, {
        route_id: routeId++, route_code: code, origin_code: origin,
        origin_airport: row.origin_airport || row.from_airport || AIRPORT_NAMES[origin] || origin,
        destination_code: destination,
        destination_airport: row.destination_airport || row.to_airport || AIRPORT_NAMES[destination] || destination
      });
    }
    const route = routeMap.get(code);
    const date = dateOnly(row.departure_date || row.date || row.travel_date || row.departure_time);
    const fare = num(row.fare_inr ?? row.price_inr ?? row.price ?? row.fare ?? row.mean_inr, NaN);
    if (!date || !Number.isFinite(fare)) continue;
    const key = `${route.route_id}|${date}`;
    if (!grouped.has(key)) grouped.set(key, { route, date, rows: [] });
    grouped.get(key).rows.push({
      fare, airline: row.airline || row.carrier || 'Unknown airline',
      flight_number: row.flight_number || row.flight_no || 'N/A',
      aircraft_model: row.aircraft_model || row.aircraft || 'Aircraft not specified',
      co2_kg: num(row.co2_kg ?? row.co2 ?? row.carbon_kg ?? row.emissions_kg),
      duration_min: num(row.duration_min ?? row.duration, 0),
      departure_time: row.departure_time || `${date} 08:00:00`,
      arrival_time: row.arrival_time || `${date} 10:30:00`
    });
  }

  const daily_fare_stats = [];
  const flight_highlights = [];
  let dailyId = 1;
  let highlightId = 1;
  for (const group of grouped.values()) {
    const stats = calculateStats(group.rows.map((row) => row.fare));
    if (!stats) continue;
    daily_fare_stats.push({
      daily_id: dailyId++, route_id: group.route.route_id, departure_date: group.date,
      flight_count: stats.count, mean_inr: stats.mean, median_inr: stats.median,
      mode_inr: stats.mode, std_dev_inr: stats.std_dev, variance_inr: stats.variance,
      iqr_inr: stats.iqr, min_inr: stats.min, max_inr: stats.max
    });
    const sorted = [...group.rows].sort((a, b) => a.fare - b.fare);
    for (const [type, flight] of [['cheapest', sorted[0]], ['highest', sorted[sorted.length - 1]]]) {
      flight_highlights.push({
        highlight_id: highlightId++, route_id: group.route.route_id,
        departure_date: group.date, highlight_type: type, airline: flight.airline,
        flight_number: flight.flight_number, aircraft_model: flight.aircraft_model,
        from_airport: group.route.origin_airport, to_airport: group.route.destination_airport,
        fare_inr: flight.fare, co2_kg: flight.co2_kg,
        departure_time: flight.departure_time, arrival_time: flight.arrival_time,
        duration_min: flight.duration_min
      });
    }
  }
  return { routes: [...routeMap.values()], daily_fare_stats, flight_highlights };
}

function normalize(input) {
  // Expected SQL-export shape: { routes: [], daily_fare_stats: [], flight_highlights: [] }
  if (Array.isArray(input?.routes) && Array.isArray(input?.daily_fare_stats)) {
    return {
      routes: input.routes,
      daily_fare_stats: input.daily_fare_stats,
      flight_highlights: Array.isArray(input.flight_highlights) ? input.flight_highlights : []
    };
  }

  // Flat records: [ ... ] or { flights: [] }, { records: [] }, { data: [] }
  const flat = Array.isArray(input) ? input
    : input?.flights || input?.records || input?.data;
  if (Array.isArray(flat) && flat.length) return fromFlatRecords(flat);

  // Nested route/date shape: { "BLR-DEL": { "YYYY-MM-DD": { mean: ... } } }
  const container = input?.routes && !Array.isArray(input.routes) ? input.routes
    : input?.data && !Array.isArray(input.data) ? input.data : input;
  const routes = [];
  const daily_fare_stats = [];
  const flight_highlights = [];
  let routeId = 1;
  let dailyId = 1;
  let highlightId = 1;
  for (const [routeCode, routeValue] of Object.entries(container || {})) {
    if (!/^[A-Za-z]{3}-[A-Za-z]{3}$/.test(routeCode) || !routeValue || typeof routeValue !== 'object') continue;
    const [origin, destination] = routeCode.toUpperCase().split('-');
    const route = {
      route_id: routeId++, route_code: `${origin}-${destination}`,
      origin_code: origin, origin_airport: routeValue.origin_airport || AIRPORT_NAMES[origin] || origin,
      destination_code: destination,
      destination_airport: routeValue.destination_airport || AIRPORT_NAMES[destination] || destination
    };
    routes.push(route);
    const days = routeValue.days || routeValue.dates || routeValue.daily || routeValue;
    const entries = Array.isArray(days)
      ? days.map((day) => [dateOnly(day.departure_date || day.date), day])
      : Object.entries(days);
    for (const [dateKey, day] of entries) {
      const date = dateOnly(dateKey);
      if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || !day || typeof day !== 'object') continue;
      const s = day.stats || day.summary || day;
      daily_fare_stats.push({
        daily_id: dailyId++, route_id: route.route_id, departure_date: date,
        flight_count: num(s.flight_count ?? s.count, 0),
        mean_inr: num(s.mean_inr ?? s.mean ?? s.avg_fare),
        median_inr: num(s.median_inr ?? s.median),
        mode_inr: num(s.mode_inr ?? s.mode),
        std_dev_inr: num(s.std_dev_inr ?? s.std_dev ?? s.std),
        variance_inr: num(s.variance_inr ?? s.variance),
        iqr_inr: num(s.iqr_inr ?? s.iqr),
        min_inr: num(s.min_inr ?? s.min ?? s.cheapest_fare),
        max_inr: num(s.max_inr ?? s.max ?? s.highest_fare)
      });
      for (const type of ['cheapest', 'highest']) {
        const flight = day[type] || day[`${type}_flight`];
        if (!flight) continue;
        flight_highlights.push({
          highlight_id: highlightId++, route_id: route.route_id,
          departure_date: date, highlight_type: type, airline: flight.airline || 'Unknown airline',
          flight_number: flight.flight_number || flight.flight_no || 'N/A',
          aircraft_model: flight.aircraft_model || flight.aircraft || 'Not specified',
          from_airport: flight.from_airport || route.origin_airport,
          to_airport: flight.to_airport || route.destination_airport,
          fare_inr: num(flight.fare_inr ?? flight.price ?? flight.fare),
          co2_kg: num(flight.co2_kg ?? flight.co2 ?? flight.carbon_kg),
          departure_time: flight.departure_time || `${date} 08:00:00`,
          arrival_time: flight.arrival_time || `${date} 10:30:00`,
          duration_min: num(flight.duration_min ?? flight.duration)
        });
      }
    }
  }
  return { routes, daily_fare_stats, flight_highlights };
}

const dataset = normalize(rawData);
export const getAllData = () => dataset;
export const getRoutes = () => dataset.routes;
export const getAirports = () => {
  const map = new Map();
  for (const route of dataset.routes) {
    map.set(route.origin_code, route.origin_airport || AIRPORT_NAMES[route.origin_code] || route.origin_code);
    map.set(route.destination_code, route.destination_airport || AIRPORT_NAMES[route.destination_code] || route.destination_code);
  }
  return [...map.entries()].map(([code, name]) => ({ code, name }));
};
export const findRoute = (origin, destination) => dataset.routes.find(
  (route) => route.origin_code === origin && route.destination_code === destination
);
export const getDailyStats = (routeId) => dataset.daily_fare_stats
  .filter((row) => String(row.route_id) === String(routeId))
  .sort((a, b) => String(a.departure_date).localeCompare(String(b.departure_date)));
export const getFlightHighlights = (routeId) => dataset.flight_highlights
  .filter((row) => String(row.route_id) === String(routeId))
  .sort((a, b) => String(a.departure_date).localeCompare(String(b.departure_date)));
