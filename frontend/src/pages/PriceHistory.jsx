import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
const inr = (value) => `₹${Math.round(Number(value) || 0).toLocaleString('en-IN')}`;

export default function PriceHistory({ data = [], historyData = [], routeCode = '' }) {
  const bestDay = [...data].sort((a, b) => a.avg_fare - b.avg_fare)[0];
  return <div className="page-content">
    <div className="page-heading"><div><h1>Price History {routeCode ? `· ${routeCode}` : ''}</h1><p className="page-subtitle">Compare average and minimum economy fares by weekday from Embedded Java H2.</p></div></div>
    {bestDay && <div className="insight-card"><span>LOWEST AVERAGE WEEKDAY</span><h2>{bestDay.day}</h2><p>Average fare {inr(bestDay.avg_fare)} · Average minimum {inr(bestDay.min_fare)}</p></div>}
    <section className="chart-container"><div className="chart-title"><div><h3>Average Fare by Weekday</h3><p>Mean and minimum fare grouped by weekday</p></div><span className="chart-tag">INR</span></div>
      {data.length ? <div className="chart"><ResponsiveContainer width="100%" height="100%"><BarChart data={data}><CartesianGrid strokeDasharray="3 3" /><XAxis dataKey="day" /><YAxis tickFormatter={(value) => `₹${value}`} /><Tooltip formatter={inr} /><Legend /><Bar dataKey="avg_fare" name="Average Fare" fill="#4f46e5" /><Bar dataKey="min_fare" name="Minimum Fare" fill="#10b981" /></BarChart></ResponsiveContainer></div> : <p className="demo-note">Weekday chart will appear when daily fare data is available.</p>}
    </section>
    <section className="table-card"><h3>Daily Breakdown</h3><div className="table-scroll"><table><thead><tr><th>Date</th><th>Day</th><th>Flights</th><th>Min</th><th>Mean</th><th>Median</th><th>Max</th></tr></thead><tbody>
      {historyData.map((row) => <tr key={row.date}><td>{row.date}</td><td>{row.weekday}</td><td>{row.flight_count}</td><td>{inr(row.min_inr)}</td><td><strong>{inr(row.mean_inr)}</strong></td><td>{inr(row.median_inr)}</td><td>{inr(row.max_inr)}</td></tr>)}
    </tbody></table></div></section>
  </div>;
}