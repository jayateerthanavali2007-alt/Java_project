import { useEffect, useMemo, useState } from 'react';
import {
  ArrowRight,
  Compass,
  Flame,
  Leaf,
  MapPin,
  Plane,
  TrendingDown,
  TrendingUp,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import {
  getAvailableRoutes,
  getCarbonData,
  getRouteHistory,
  getSummary,
} from '../services/api.js';

const inr = (value) =>
  value == null || !Number.isFinite(Number(value))
    ? '—'
    : `₹${Math.round(Number(value)).toLocaleString('en-IN')}`;

// Real geographic coordinates (lat, lon) for all 28 BharatAir airports
const AIRPORT_COORDS = {
  AMD: { lat: 23.0772, lon: 72.6347, city: 'Ahmedabad' },
  ATQ: { lat: 31.7096, lon: 74.7973, city: 'Amritsar' },
  BBI: { lat: 20.2444, lon: 85.8178, city: 'Bhubaneswar' },
  BLR: { lat: 13.1986, lon: 77.7066, city: 'Bengaluru' },
  BOM: { lat: 19.0896, lon: 72.8656, city: 'Mumbai' },
  CCJ: { lat: 11.1368, lon: 75.9553, city: 'Kozhikode' },
  CCU: { lat: 22.6547, lon: 88.4467, city: 'Kolkata' },
  CJB: { lat: 11.0300, lon: 77.0434, city: 'Coimbatore' },
  COK: { lat: 10.1520, lon: 76.4019, city: 'Kochi' },
  DEL: { lat: 28.5562, lon: 77.1000, city: 'New Delhi' },
  GAU: { lat: 26.1061, lon: 91.5859, city: 'Guwahati' },
  GOI: { lat: 15.3808, lon: 73.8314, city: 'Goa' },
  HYD: { lat: 17.2403, lon: 78.4294, city: 'Hyderabad' },
  IDR: { lat: 22.7218, lon: 75.8011, city: 'Indore' },
  IXB: { lat: 26.6812, lon: 88.3286, city: 'Bagdogra' },
  IXC: { lat: 30.6735, lon: 76.7885, city: 'Chandigarh' },
  IXR: { lat: 23.3143, lon: 85.3217, city: 'Ranchi' },
  JAI: { lat: 26.8242, lon: 75.8122, city: 'Jaipur' },
  LKO: { lat: 26.7606, lon: 80.8893, city: 'Lucknow' },
  MAA: { lat: 12.9941, lon: 80.1709, city: 'Chennai' },
  NAG: { lat: 21.0922, lon: 79.0472, city: 'Nagpur' },
  PAT: { lat: 25.5913, lon: 85.0880, city: 'Patna' },
  PNQ: { lat: 18.5821, lon: 73.9197, city: 'Pune' },
  RPR: { lat: 21.1804, lon: 81.7388, city: 'Raipur' },
  SXR: { lat: 33.9871, lon: 74.7743, city: 'Srinagar' },
  TRV: { lat: 8.4821, lon: 76.9201, city: 'Thiruvananthapuram' },
  VNS: { lat: 25.4524, lon: 82.8593, city: 'Varanasi' },
  VTZ: { lat: 17.7212, lon: 83.2245, city: 'Visakhapatnam' },
};

// Map projection bounds for India (equirectangular fit inside 560 x 620 SVG)
const MAP_W = 560;
const MAP_H = 620;
const LON_MIN = 67.5;
const LON_MAX = 97.5;
const LAT_MIN = 6.5;
const LAT_MAX = 36.8;

function project(lat, lon) {
  const x = ((lon - LON_MIN) / (LON_MAX - LON_MIN)) * (MAP_W - 40) + 20;
  const y = ((LAT_MAX - lat) / (LAT_MAX - LAT_MIN)) * (MAP_H - 40) + 20;
  return { x, y };
}

// Haversine great-circle distance in km
function haversineKm(c1, c2) {
  if (!c1 || !c2) return 0;
  const R = 6371;
  const dLat = ((c2.lat - c1.lat) * Math.PI) / 180;
  const dLon = ((c2.lon - c1.lon) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos((c1.lat * Math.PI) / 180) *
      Math.cos((c2.lat * Math.PI) / 180) *
      Math.sin(dLon / 2) ** 2;
  return Math.round(R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a)));
}

// Stylized India outline in geographic [lon, lat] coordinates
const INDIA_OUTLINE = [
  [74.3, 36.4], [75.8, 36.1], [77.6, 35.6], [79.1, 34.4], [79.8, 32.8],
  [78.9, 31.3], [80.8, 30.1], [81.2, 29.0], [80.3, 28.5], [82.5, 27.6],
  [85.0, 26.8], [87.4, 26.5], [88.2, 27.4], [89.0, 27.2], [89.8, 26.7],
  [91.7, 26.8], [92.8, 27.5], [94.8, 28.6], [96.5, 28.2], [97.0, 27.2],
  [95.4, 26.3], [94.6, 24.8], [93.4, 23.0], [92.7, 22.0], [92.1, 22.6],
  [92.0, 24.2], [91.4, 24.8], [89.9, 25.4], [89.0, 25.0], [88.9, 23.5],
  [89.0, 21.7], [87.9, 21.5], [86.8, 20.4], [85.3, 19.3], [83.9, 18.2],
  [82.4, 16.7], [80.8, 15.8], [80.2, 13.8], [80.2, 12.0], [79.8, 10.3],
  [78.9, 9.2], [77.5, 8.1], [76.5, 8.9], [75.8, 11.2], [74.9, 12.8],
  [73.8, 15.5], [72.9, 18.0], [72.7, 20.1], [72.6, 21.4], [71.1, 20.7],
  [69.6, 22.2], [68.8, 23.2], [69.2, 24.0], [70.7, 24.6], [70.1, 26.6],
  [69.8, 27.9], [71.1, 28.7], [72.8, 30.2], [74.4, 31.6], [74.6, 33.1],
  [73.8, 34.4], [74.3, 36.4],
];

const INDIA_PATH = INDIA_OUTLINE.map(([lon, lat], i) => {
  const { x, y } = project(lat, lon);
  return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
}).join(' ') + ' Z';

// Curved arc between two points on the SVG map
function arcPath(p1, p2) {
  const mx = (p1.x + p2.x) / 2;
  const my = (p1.y + p2.y) / 2;
  const dx = p2.x - p1.x;
  const dy = p2.y - p1.y;
  const dist = Math.hypot(dx, dy) || 1;
  const bend = Math.min(48, dist * 0.2);
  const cx = mx - (dy / dist) * bend;
  const cy = my + (dx / dist) * bend;
  return `M${p1.x.toFixed(1)},${p1.y.toFixed(1)} Q${cx.toFixed(1)},${cy.toFixed(1)} ${p2.x.toFixed(1)},${p2.y.toFixed(1)}`;
}

// Color helper based on mode & value range
function getArcColor(val, min, max, mode) {
  if (val == null || !Number.isFinite(val)) return '#94a3b8';
  const ratio = max > min ? Math.max(0, Math.min(1, (val - min) / (max - min))) : 0.5;
  if (mode === 'carbon') {
    if (ratio < 0.35) return '#16a34a';
    if (ratio < 0.7) return '#eab308';
    return '#ea580c';
  }
  if (mode === 'volatility') {
    if (ratio < 0.35) return '#06b6d4';
    if (ratio < 0.7) return '#6366f1';
    return '#e11d48';
  }
  // fare mode
  if (ratio < 0.33) return '#10b981';
  if (ratio < 0.66) return '#f59e0b';
  return '#ef4444';
}

function getVolatilityLabel(stdDev, mean) {
  if (!stdDev || !mean) return { label: 'Stable', cls: 'badge-good' };
  const cv = (stdDev / mean) * 100;
  if (cv >= 28) return { label: 'High Surge Risk', cls: 'badge-warn' };
  if (cv >= 16) return { label: 'Moderate Swing', cls: 'badge-neutral' };
  return { label: 'Calm & Stable', cls: 'badge-good' };
}

export default function RouteMap({
  defaultOrigin = 'BLR',
  defaultDestination = 'DEL',
  onAnalyzeRoute,
}) {
  const [routes, setRoutes] = useState([]);
  const [selectedHub, setSelectedHub] = useState(defaultOrigin);
  const [direction, setDirection] = useState('outgoing'); // outgoing | incoming
  const [colorMode, setColorMode] = useState('fare'); // fare | volatility | carbon
  const [routeMetrics, setRouteMetrics] = useState({}); // { "BLR-DEL": { summary, avgCo2, distanceKm } }
  const [loadingHub, setLoadingHub] = useState(false);
  const [selectedRouteKey, setSelectedRouteKey] = useState(`${defaultOrigin}-${defaultDestination}`);
  const [selectedHistory, setSelectedHistory] = useState([]);
  const [selectedCarbon, setSelectedCarbon] = useState([]);
  const [hoveredCode, setHoveredCode] = useState(null);
  const [errorMsg, setErrorMsg] = useState('');

  // Load all available routes once
  useEffect(() => {
    let alive = true;
    getAvailableRoutes()
      .then((list) => {
        if (!alive) return;
        setRoutes(list || []);
        if (list?.length && !list.some((r) => r.origin_code === selectedHub || r.destination_code === selectedHub)) {
          setSelectedHub(list[0].origin_code);
        }
      })
      .catch((err) => {
        if (alive) setErrorMsg(`Could not load routes: ${err.message}`);
      });
    return () => {
      alive = false;
    };
  }, []);

  // Airports present in DB
  const airports = useMemo(() => {
    const map = new Map();
    for (const r of routes) {
      if (!map.has(r.origin_code)) {
        map.set(r.origin_code, { code: r.origin_code, name: r.origin_airport || r.origin_code, out: 0, inc: 0 });
      }
      if (!map.has(r.destination_code)) {
        map.set(r.destination_code, { code: r.destination_code, name: r.destination_airport || r.destination_code, out: 0, inc: 0 });
      }
      map.get(r.origin_code).out += 1;
      map.get(r.destination_code).inc += 1;
    }
    return [...map.values()].sort((a, b) => a.code.localeCompare(b.code));
  }, [routes]);

  // Connected routes for the selected hub & direction
  const activeRoutes = useMemo(() => {
    return routes.filter((r) =>
      direction === 'outgoing' ? r.origin_code === selectedHub : r.destination_code === selectedHub
    );
  }, [routes, selectedHub, direction]);

  // Fetch metrics for activeRoutes in parallel (small batches so backend stays snappy)
  useEffect(() => {
    if (!activeRoutes.length) return;
    let cancelled = false;
    const missing = activeRoutes.filter((r) => !routeMetrics[`${r.origin_code}-${r.destination_code}`]);
    if (!missing.length) return;

    async function fetchBatch() {
      setLoadingHub(true);
      const next = {};
      const chunkSize = 6;
      for (let i = 0; i < missing.length; i += chunkSize) {
        if (cancelled) return;
        const slice = missing.slice(i, i + chunkSize);
        const results = await Promise.all(
          slice.map(async (r) => {
            const key = `${r.origin_code}-${r.destination_code}`;
            try {
              const [summary, carbon] = await Promise.all([
                getSummary(r.origin_code, r.destination_code),
                getCarbonData(r.origin_code, r.destination_code),
              ]);
              const validCo2 = carbon.filter((c) => c.co2_kg > 0);
              const avgCo2 = validCo2.length
                ? Number((validCo2.reduce((s, c) => s + c.co2_kg, 0) / validCo2.length).toFixed(1))
                : null;
              return [
                key,
                {
                  summary,
                  avgCo2,
                  distanceKm: haversineKm(AIRPORT_COORDS[r.origin_code], AIRPORT_COORDS[r.destination_code]),
                },
              ];
            } catch {
              return [
                key,
                {
                  summary: null,
                  avgCo2: null,
                  distanceKm: haversineKm(AIRPORT_COORDS[r.origin_code], AIRPORT_COORDS[r.destination_code]),
                },
              ];
            }
          })
        );
        for (const [k, v] of results) next[k] = v;
        if (!cancelled) {
          setRouteMetrics((prev) => ({ ...prev, ...next }));
        }
      }
      if (!cancelled) setLoadingHub(false);
    }

    fetchBatch();
    return () => {
      cancelled = true;
    };
  }, [activeRoutes]);

  // Keep selectedRouteKey valid for the current hub
  useEffect(() => {
    if (!activeRoutes.length) return;
    const stillValid = activeRoutes.some(
      (r) => `${r.origin_code}-${r.destination_code}` === selectedRouteKey
    );
    if (!stillValid) {
      const preferred = activeRoutes.find(
        (r) => `${r.origin_code}-${r.destination_code}` === `${defaultOrigin}-${defaultDestination}`
      );
      const pick = preferred || activeRoutes[0];
      setSelectedRouteKey(`${pick.origin_code}-${pick.destination_code}`);
    }
  }, [activeRoutes, selectedRouteKey, defaultOrigin, defaultDestination]);

  // Fetch detailed history & carbon for the inspected route
  useEffect(() => {
    if (!selectedRouteKey || !selectedRouteKey.includes('-')) return;
    const [from, to] = selectedRouteKey.split('-');
    let alive = true;
    Promise.all([
      getRouteHistory(from, to).catch(() => []),
      getCarbonData(from, to).catch(() => []),
    ]).then(([hist, carb]) => {
      if (!alive) return;
      setSelectedHistory(hist);
      setSelectedCarbon(carb);
    });
    return () => {
      alive = false;
    };
  }, [selectedRouteKey]);

  // Compute metric ranges for color scaling
  const metricValues = useMemo(() => {
    const vals = [];
    for (const r of activeRoutes) {
      const m = routeMetrics[`${r.origin_code}-${r.destination_code}`];
      if (!m) continue;
      if (colorMode === 'fare' && m.summary?.mean_inr) vals.push(m.summary.mean_inr);
      if (colorMode === 'volatility' && m.summary?.std_dev_inr && m.summary?.mean_inr) {
        vals.push((m.summary.std_dev_inr / m.summary.mean_inr) * 100);
      }
      if (colorMode === 'carbon' && m.avgCo2) vals.push(m.avgCo2);
    }
    return {
      min: vals.length ? Math.min(...vals) : 0,
      max: vals.length ? Math.max(...vals) : 1,
    };
  }, [activeRoutes, routeMetrics, colorMode]);

  const rankedRoutes = useMemo(() => {
    return [...activeRoutes]
      .map((r) => {
        const key = `${r.origin_code}-${r.destination_code}`;
        const m = routeMetrics[key] || {};
        return {
          ...r,
          key,
          mean: m.summary?.mean_inr ?? null,
          min: m.summary?.min_inr ?? null,
          max: m.summary?.max_inr ?? null,
          stdDev: m.summary?.std_dev_inr ?? null,
          avgCo2: m.avgCo2 ?? null,
          distanceKm: m.distanceKm ?? haversineKm(AIRPORT_COORDS[r.origin_code], AIRPORT_COORDS[r.destination_code]),
          days: m.summary?.days_covered ?? 0,
        };
      })
      .sort((a, b) => (a.mean ?? 1e9) - (b.mean ?? 1e9));
  }, [activeRoutes, routeMetrics]);

  const cheapestRoute = rankedRoutes.find((r) => r.mean != null);
  const priciestRoute = [...rankedRoutes].reverse().find((r) => r.mean != null);
  const avgDistance = rankedRoutes.length
    ? Math.round(rankedRoutes.reduce((s, r) => s + r.distanceKm, 0) / rankedRoutes.length)
    : 0;

  const selectedRoute = rankedRoutes.find((r) => r.key === selectedRouteKey) || rankedRoutes[0];
  const greenestAirline = useMemo(() => {
    const valid = selectedCarbon.filter((c) => c.co2_kg > 0);
    if (!valid.length) return null;
    const map = new Map();
    for (const f of valid) {
      const item = map.get(f.airline) || { airline: f.airline, total: 0, count: 0 };
      item.total += f.co2_kg;
      item.count += 1;
      map.set(f.airline, item);
    }
    return [...map.values()]
      .map((i) => ({ airline: i.airline, avg: Number((i.total / i.count).toFixed(1)) }))
      .sort((a, b) => a.avg - b.avg)[0];
  }, [selectedCarbon]);

  const vol = selectedRoute ? getVolatilityLabel(selectedRoute.stdDev, selectedRoute.mean) : null;
  const hubInfo = AIRPORT_COORDS[selectedHub];

  const valueForArc = (r) => {
    const m = routeMetrics[`${r.origin_code}-${r.destination_code}`];
    if (!m) return null;
    if (colorMode === 'carbon') return m.avgCo2;
    if (colorMode === 'volatility') {
      return m.summary?.std_dev_inr && m.summary?.mean_inr
        ? (m.summary.std_dev_inr / m.summary.mean_inr) * 100
        : null;
    }
    return m.summary?.mean_inr ?? null;
  };

  return (
    <div className="page-content">
      <div className="page-heading">
        <div>
          <h1>Interactive India Route Map</h1>
          <p className="page-subtitle">
            Click any airport on the map to explore live connected routes from Embedded Java H2. Arcs are color-coded by fare, surge volatility, or carbon footprint.
          </p>
        </div>
        <div className="map-controls">
          <div className="segmented-toggle" role="group" aria-label="Route direction">
            <button
              className={direction === 'outgoing' ? 'active' : ''}
              onClick={() => setDirection('outgoing')}
            >
              Outgoing
            </button>
            <button
              className={direction === 'incoming' ? 'active' : ''}
              onClick={() => setDirection('incoming')}
            >
              Incoming
            </button>
          </div>
          <select
            className="map-select"
            value={colorMode}
            onChange={(e) => setColorMode(e.target.value)}
            aria-label="Color arcs by"
          >
            <option value="fare">Color by Avg Fare (₹)</option>
            <option value="volatility">Color by Surge Risk (%)</option>
            <option value="carbon">Color by CO₂ Emissions</option>
          </select>
        </div>
      </div>

      {errorMsg && <div className="status-message status-error" style={{ margin: '16px 0 0' }}>{errorMsg}</div>}

      <section className="kpi-strip" style={{ marginTop: 18 }}>
        <div className="kpi-tile">
          <span>SELECTED HUB</span>
          <strong>{selectedHub} · {hubInfo?.city || 'India'}</strong>
          <small>{activeRoutes.length} {direction} routes in H2 DB</small>
        </div>
        <div className="kpi-tile">
          <span><TrendingDown size={12} style={{ verticalAlign: 'middle', marginRight: 4 }} />CHEAPEST ROUTE</span>
          <strong>{cheapestRoute ? `${cheapestRoute.origin_code} → ${cheapestRoute.destination_code}` : '—'}</strong>
          <small>{cheapestRoute ? `${inr(cheapestRoute.mean)} avg fare` : 'Loading fares...'}</small>
        </div>
        <div className="kpi-tile">
          <span><TrendingUp size={12} style={{ verticalAlign: 'middle', marginRight: 4 }} />PRICIEST ROUTE</span>
          <strong>{priciestRoute ? `${priciestRoute.origin_code} → ${priciestRoute.destination_code}` : '—'}</strong>
          <small>{priciestRoute ? `${inr(priciestRoute.mean)} avg fare` : 'Loading fares...'}</small>
        </div>
        <div className="kpi-tile">
          <span><Compass size={12} style={{ verticalAlign: 'middle', marginRight: 4 }} />AVG NETWORK DISTANCE</span>
          <strong>{avgDistance ? `${avgDistance.toLocaleString('en-IN')} km` : '—'}</strong>
          <small>{loadingHub ? 'Refreshing live route stats...' : 'Great-circle estimate'}</small>
        </div>
      </section>

      <section className="route-map-layout">
        <div className="map-card">
          <div className="chart-title" style={{ marginBottom: 12 }}>
            <div>
              <h3>India Domestic Flight Network</h3>
              <p>Click an airport node to switch hub · Click any route arc to inspect</p>
            </div>
            <div className="map-legend">
              <span><i style={{ background: colorMode === 'volatility' ? '#06b6d4' : '#10b981' }} /> Low</span>
              <span><i style={{ background: colorMode === 'volatility' ? '#6366f1' : '#f59e0b' }} /> Mid</span>
              <span><i style={{ background: colorMode === 'volatility' ? '#e11d48' : '#ef4444' }} /> High</span>
            </div>
          </div>

          <div className="india-svg-wrap">
            <svg viewBox={`0 0 ${MAP_W} ${MAP_H}`} className="india-svg" role="img" aria-label="Interactive map of Indian domestic flight routes">
              <defs>
                <radialGradient id="oceanGlow" cx="50%" cy="48%" r="55%">
                  <stop offset="0%" stopColor="#1e293b" />
                  <stop offset="100%" stopColor="#0f172a" />
                </radialGradient>
                <linearGradient id="indiaFill" x1="0" y1="0" x2="1" y2="1">
                  <stop offset="0%" stopColor="#26334d" />
                  <stop offset="100%" stopColor="#1b253a" />
                </linearGradient>
                <filter id="arcGlow" x="-20%" y="-20%" width="140%" height="140%">
                  <feGaussianBlur stdDeviation="2.2" result="blur" />
                  <feMerge>
                    <feMergeNode in="blur" />
                    <feMergeNode in="SourceGraphic" />
                  </feMerge>
                </filter>
              </defs>

              {/* Background ocean */}
              <rect width={MAP_W} height={MAP_H} rx="14" fill="url(#oceanGlow)" />

              {/* Subtle lat/lon grid */}
              {[10, 15, 20, 25, 30, 35].map((lat) => {
                const y = project(lat, LON_MIN).y;
                return (
                  <line key={`lat-${lat}`} x1="0" y1={y} x2={MAP_W} y2={y} stroke="#334155" strokeWidth="0.6" strokeDasharray="3 6" opacity="0.5" />
                );
              })}
              {[70, 75, 80, 85, 90, 95].map((lon) => {
                const x = project(LAT_MIN, lon).x;
                return (
                  <line key={`lon-${lon}`} x1={x} y1="0" x2={x} y2={MAP_H} stroke="#334155" strokeWidth="0.6" strokeDasharray="3 6" opacity="0.5" />
                );
              })}

              {/* India landmass silhouette */}
              <path d={INDIA_PATH} fill="url(#indiaFill)" stroke="#475569" strokeWidth="1.5" strokeLinejoin="round" />

              {/* Route arcs */}
              {activeRoutes.map((r) => {
                const c1 = AIRPORT_COORDS[r.origin_code];
                const c2 = AIRPORT_COORDS[r.destination_code];
                if (!c1 || !c2) return null;
                const p1 = project(c1.lat, c1.lon);
                const p2 = project(c2.lat, c2.lon);
                const key = `${r.origin_code}-${r.destination_code}`;
                const isSelected = key === selectedRouteKey;
                const color = getArcColor(valueForArc(r), metricValues.min, metricValues.max, colorMode);
                return (
                  <g key={key} className="route-arc-group" onClick={() => setSelectedRouteKey(key)}>
                    <path
                      d={arcPath(p1, p2)}
                      fill="none"
                      stroke="transparent"
                      strokeWidth="12"
                      style={{ cursor: 'pointer' }}
                    />
                    <path
                      d={arcPath(p1, p2)}
                      fill="none"
                      stroke={isSelected ? '#ffffff' : color}
                      strokeWidth={isSelected ? 3.2 : 1.7}
                      strokeOpacity={isSelected ? 1 : 0.72}
                      filter={isSelected ? 'url(#arcGlow)' : undefined}
                      className={isSelected ? 'arc-selected' : 'arc-line'}
                      style={{ cursor: 'pointer' }}
                    />
                  </g>
                );
              })}

              {/* Airport nodes */}
              {airports.map((a) => {
                const coord = AIRPORT_COORDS[a.code];
                if (!coord) return null;
                const { x, y } = project(coord.lat, coord.lon);
                const isHub = a.code === selectedHub;
                const isConnected = activeRoutes.some(
                  (r) => r.origin_code === a.code || r.destination_code === a.code
                );
                const isHovered = hoveredCode === a.code;
                const isRouteTarget =
                  selectedRoute &&
                  (selectedRoute.origin_code === a.code || selectedRoute.destination_code === a.code);

                return (
                  <g
                    key={a.code}
                    transform={`translate(${x}, ${y})`}
                    style={{ cursor: 'pointer' }}
                    onMouseEnter={() => setHoveredCode(a.code)}
                    onMouseLeave={() => setHoveredCode(null)}
                    onClick={() => {
                      if (a.code !== selectedHub && isConnected) {
                        const key =
                          direction === 'outgoing'
                            ? `${selectedHub}-${a.code}`
                            : `${a.code}-${selectedHub}`;
                        setSelectedRouteKey(key);
                      }
                      setSelectedHub(a.code);
                    }}
                  >
                    {isHub && (
                      <circle r="15" fill="#818cf8" opacity="0.24" className="hub-pulse" />
                    )}
                    <circle
                      r={isHub ? 7.5 : isRouteTarget ? 6 : isConnected ? 4.8 : 3.2}
                      fill={isHub ? '#818cf8' : isRouteTarget ? '#ffffff' : isConnected ? '#38bdf8' : '#64748b'}
                      stroke="#0f172a"
                      strokeWidth={isHub ? 2 : 1.2}
                    />
                    {(isHub || isRouteTarget || isHovered) && (
                      <g transform="translate(0, -14)">
                        <rect
                          x="-24"
                          y="-13"
                          width="48"
                          height="16"
                          rx="5"
                          fill="#0f172a"
                          stroke={isHub ? '#818cf8' : '#475569'}
                          strokeWidth="1"
                          opacity="0.95"
                        />
                        <text
                          textAnchor="middle"
                          y="-2"
                          fill="#f8fafc"
                          fontSize="9.5"
                          fontWeight="700"
                        >
                          {a.code}
                        </text>
                      </g>
                    )}
                  </g>
                );
              })}
            </svg>
          </div>
          {hoveredCode && (
            <div className="map-hover-bar">
              <MapPin size={14} />
              <strong>{hoveredCode}</strong> — {AIRPORT_COORDS[hoveredCode]?.city || hoveredCode}
              <span className="helper-text" style={{ marginLeft: 'auto' }}>
                Click to set as active hub
              </span>
            </div>
          )}
        </div>

        <aside className="map-inspector">
          <div className="rec-card" style={{ marginBottom: 18 }}>
            <div className="rec-header">
              <div className="rec-title-wrap">
                <Plane size={18} />
                <h3>
                  {selectedRoute
                    ? `${selectedRoute.origin_code} → ${selectedRoute.destination_code}`
                    : 'Select a Route'}
                </h3>
              </div>
              {vol && <span className={`rec-badge ${vol.cls}`}>{vol.label}</span>}
            </div>

            {selectedRoute ? (
              <>
                <p className="source-pill">
                  {AIRPORT_COORDS[selectedRoute.origin_code]?.city || selectedRoute.origin_code} to{' '}
                  {AIRPORT_COORDS[selectedRoute.destination_code]?.city || selectedRoute.destination_code} ·{' '}
                  <strong>{selectedRoute.distanceKm.toLocaleString('en-IN')} km</strong> · {selectedRoute.days} days tracked
                </p>
                <div className="rec-metrics">
                  <div>
                    <span>AVG FARE</span>
                    <strong>{inr(selectedRoute.mean)}</strong>
                  </div>
                  <div>
                    <span>LOWEST</span>
                    <strong style={{ color: '#15803d' }}>{inr(selectedRoute.min)}</strong>
                  </div>
                  <div>
                    <span>HIGHEST</span>
                    <strong style={{ color: '#b91c1c' }}>{inr(selectedRoute.max)}</strong>
                  </div>
                </div>
                <div className="rec-meta" style={{ marginBottom: 12 }}>
                  <p>
                    <Flame size={13} style={{ verticalAlign: 'middle', marginRight: 5, color: '#6366f1' }} />
                    Fare Std Dev: <strong>{inr(selectedRoute.stdDev)}</strong>
                  </p>
                  <p>
                    <Leaf size={13} style={{ verticalAlign: 'middle', marginRight: 5, color: '#16a34a' }} />
                    Avg CO₂: <strong>{selectedRoute.avgCo2 ? `${selectedRoute.avgCo2} kg` : '—'}</strong>
                    {greenestAirline ? ` · Greenest: ${greenestAirline.airline} (${greenestAirline.avg} kg)` : ''}
                  </p>
                </div>

                {selectedHistory.length > 0 && (
                  <div style={{ width: '100%', height: 155, marginBottom: 14 }}>
                    <ResponsiveContainer width="100%" height="100%">
                      <AreaChart data={selectedHistory}>
                        <defs>
                          <linearGradient id="miniFare" x1="0" y1="0" x2="0" y2="1">
                            <stop offset="5%" stopColor="#6366f1" stopOpacity={0.35} />
                            <stop offset="95%" stopColor="#6366f1" stopOpacity={0.02} />
                          </linearGradient>
                        </defs>
                        <XAxis dataKey="shortDate" tick={{ fontSize: 10 }} />
                        <YAxis hide domain={['dataMin - 400', 'dataMax + 400']} />
                        <Tooltip formatter={(v) => inr(v)} />
                        <Area type="monotone" dataKey="mean_inr" name="Mean Fare" stroke="#4f46e5" strokeWidth={2} fill="url(#miniFare)" />
                      </AreaChart>
                    </ResponsiveContainer>
                  </div>
                )}

                {onAnalyzeRoute && (
                  <button
                    className="search-button"
                    style={{ width: '100%', marginTop: 0 }}
                    onClick={() => onAnalyzeRoute(selectedRoute.origin_code, selectedRoute.destination_code)}
                  >
                    Open Full Analysis <ArrowRight size={16} />
                  </button>
                )}
              </>
            ) : (
              <p className="demo-note">Click any airport dot or flight arc on the map to inspect its live statistics.</p>
            )}
          </div>

          <div className="rec-card">
            <div className="rec-header">
              <div className="rec-title-wrap">
                <MapPin size={16} />
                <h3>Switch Hub Airport</h3>
              </div>
              <span className="chart-tag">{airports.length} cities</span>
            </div>
            <div className="hub-chip-grid">
              {airports.map((a) => (
                <button
                  key={a.code}
                  className={`hub-chip ${a.code === selectedHub ? 'active' : ''}`}
                  onClick={() => setSelectedHub(a.code)}
                  title={`${AIRPORT_COORDS[a.code]?.city || a.name} (${a.out} out / ${a.inc} in)`}
                >
                  {a.code}
                </button>
              ))}
            </div>
          </div>
        </aside>
      </section>

      <section className="table-card">
        <h3>
          {direction === 'outgoing' ? `Routes from ${selectedHub}` : `Routes to ${selectedHub}`} ({rankedRoutes.length})
        </h3>
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th>Route</th>
                <th>Cities</th>
                <th>Distance</th>
                <th>Min Fare</th>
                <th>Avg Fare</th>
                <th>Max Fare</th>
                <th>Avg CO₂</th>
                <th>Risk</th>
              </tr>
            </thead>
            <tbody>
              {rankedRoutes.map((r) => {
                const v = getVolatilityLabel(r.stdDev, r.mean);
                const isSel = r.key === selectedRouteKey;
                return (
                  <tr
                    key={r.key}
                    onClick={() => setSelectedRouteKey(r.key)}
                    style={{
                      cursor: 'pointer',
                      background: isSel ? '#eef2ff' : undefined,
                    }}
                  >
                    <td><strong>{r.origin_code} → {r.destination_code}</strong></td>
                    <td>{AIRPORT_COORDS[r.origin_code]?.city || r.origin_code} → {AIRPORT_COORDS[r.destination_code]?.city || r.destination_code}</td>
                    <td>{r.distanceKm.toLocaleString('en-IN')} km</td>
                    <td style={{ color: '#15803d', fontWeight: 600 }}>{inr(r.min)}</td>
                    <td><strong>{inr(r.mean)}</strong></td>
                    <td>{inr(r.max)}</td>
                    <td>{r.avgCo2 ? `${r.avgCo2} kg` : '—'}</td>
                    <td><span className={`rec-badge inline-badge ${v.cls}`}>{v.label}</span></td>
                  </tr>
                );
              })}
              {!rankedRoutes.length && (
                <tr>
                  <td colSpan="8">No routes available for this hub and direction.</td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
