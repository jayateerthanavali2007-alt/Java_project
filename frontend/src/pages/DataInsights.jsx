const inr = (value) => `₹${Math.round(Number(value) || 0).toLocaleString('en-IN')}`;
export default function DataInsights({ summary }) {
  if (!summary) return <div className="page-content"><h1>Data Insights</h1><p className="page-subtitle">No statistics found for this route. Add daily fare records to your JSON file.</p></div>;
  const cards = [
    ['MEAN FARE', inr(summary.mean_inr), 'Average daily mean fare'],
    ['MEDIAN FARE', inr(summary.median_inr), 'Middle fare benchmark'],
    ['MODE FARE', inr(summary.mode_inr), 'Most frequent fare'],
    ['STANDARD DEVIATION', inr(summary.std_dev_inr), 'Fare variation'],
    ['VARIANCE', Number(summary.variance_inr || 0).toLocaleString('en-IN'), 'Squared variation'],
    ['INTERQUARTILE RANGE', inr(summary.iqr_inr), 'Q3 minus Q1']
  ];
  return <div className="page-content">
    <h1>Data Insights</h1><p className="page-subtitle">{summary.route_code} · {summary.days_covered} days · {summary.date_range} · {summary.total_flights.toLocaleString('en-IN')} flights</p>
    <section className="stats-grid">{cards.map(([label, value, note]) => <div className="mini-card stat-card" key={label}><span>{label}</span><h2>{value}</h2><p>{note}</p></div>)}</section>
    <section className="bottom-cards"><div className="mini-card"><span>LOWEST FARE</span><h2>{inr(summary.cheapest_flight?.fare_inr ?? summary.min_inr)}</h2><p>{summary.cheapest_flight ? `${summary.cheapest_flight.airline} · ${summary.cheapest_flight.flight_number} · ${summary.cheapest_flight.departure_date}` : 'Minimum fare in daily statistics.'}</p></div>
      <div className="mini-card"><span>HIGHEST FARE</span><h2>{inr(summary.highest_flight?.fare_inr ?? summary.max_inr)}</h2><p>{summary.highest_flight ? `${summary.highest_flight.airline} · ${summary.highest_flight.flight_number} · ${summary.highest_flight.departure_date}` : 'Maximum fare in daily statistics.'}</p></div></section>
  </div>;
}