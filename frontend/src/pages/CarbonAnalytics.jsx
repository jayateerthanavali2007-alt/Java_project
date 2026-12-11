import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
const inr = (value) => `₹${Math.round(Number(value) || 0).toLocaleString('en-IN')}`;

export default function CarbonAnalytics({ flights = [], routeCode = '' }) {
  const valid = flights.filter((flight) => Number(flight.co2_kg) > 0);
  const map = new Map();
  for (const flight of valid) {
    const item = map.get(flight.airline) || { airline: flight.airline, total: 0, count: 0 };
    item.total += Number(flight.co2_kg); item.count += 1; map.set(flight.airline, item);
  }
  const chartData = [...map.values()].map((item) => ({ airline: item.airline, avg_co2: Number((item.total / item.count).toFixed(1)) })).sort((a, b) => a.avg_co2 - b.avg_co2);
  return <div className="page-content">
    <h1>Carbon Analytics {routeCode ? `· ${routeCode}` : ''}</h1><p className="page-subtitle">Compare estimated emissions per passenger from Embedded Java H2 flight highlights. CO₂ values depend on source data and methodology.</p>
    {chartData[0] && <div className="insight-card carbon-insight"><span>LOWEST AVERAGE EMISSIONS IN THIS DATA</span><h2>{chartData[0].airline}</h2><p><strong>{chartData[0].avg_co2} kg CO₂</strong> average in the selected route records.</p></div>}
    <section className="chart-container"><div className="chart-title"><div><h3>Average CO₂ by Airline</h3><p>Estimated kg CO₂ per passenger</p></div><span className="chart-tag">kg CO₂</span></div>
      {chartData.length ? <div className="chart"><ResponsiveContainer width="100%" height="100%"><BarChart data={chartData}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="airline" /><YAxis /><Tooltip formatter={(value) => `${value} kg CO₂`} /><Bar dataKey="avg_co2" name="Average CO₂" fill="#16a34a" /></BarChart></ResponsiveContainer></div> : <p className="demo-note">No CO₂ data is available. Include a co2_kg or carbon_kg field in your flight records.</p>}
    </section>
    <section className="table-card"><h3>Flight Fare & Emissions Records</h3><div className="table-scroll"><table><thead><tr><th>Date</th><th>Type</th><th>Airline</th><th>Flight</th><th>Aircraft</th><th>Duration</th><th>Fare</th><th>CO₂</th></tr></thead><tbody>
      {flights.map((flight, index) => <tr key={flight.id || index}><td>{flight.departure_date}</td><td>{flight.highlight_type}</td><td>{flight.airline}</td><td>{flight.flight_number}</td><td>{flight.aircraft_model}</td><td>{flight.duration_min || '—'} min</td><td>{inr(flight.fare_inr)}</td><td>{flight.co2_kg ? `${flight.co2_kg} kg` : '—'}</td></tr>)}
      {!flights.length && <tr><td colSpan="8">No flight highlight records found for this route.</td></tr>}
    </tbody></table></div></section>
  </div>;
}