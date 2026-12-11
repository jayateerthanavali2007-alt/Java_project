import { ArrowLeftRight, CalendarDays, CalendarRange, Clock, Leaf, Search, Sparkles, Tag } from 'lucide-react';
import { Area, AreaChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';

const inr = (value) => value == null || !Number.isFinite(Number(value))
  ? '—' : `₹${Math.round(Number(value)).toLocaleString('en-IN')}`;

const BADGE_CLASS = {
  'Great Deal': 'badge-good',
  'Book Now': 'badge-good',
  'Fair Price': 'badge-neutral',
  'Price Uncertain': 'badge-neutral',
  Expensive: 'badge-warn',
  Wait: 'badge-warn',
  'Not Enough Data': 'badge-muted',
  High: 'badge-good',
  Medium: 'badge-neutral',
  Low: 'badge-muted',
};

export default function Home({
  origin,
  destination,
  setOrigin,
  setDestination,
  date,
  setDate,
  rangeStart,
  rangeEnd,
  onRangeChange,
  quotedFare,
  setQuotedFare,
  onSearch,
  airfareIndex,
  historyData,
  flights,
  airports,
  recommendations,
  cheapestDates,
  alternatives,
  loading,
}) {
  const options = airports.length ? airports : [{ code: 'BLR', name: 'Bengaluru' }, { code: 'DEL', name: 'New Delhi' }];
  const selected = historyData.find((row) => row.date === date) || historyData[0];
  const lowestCarbon = flights.filter((row) => row.co2_kg > 0).sort((a, b) => a.co2_kg - b.co2_kg)[0];
  const cheapest = flights.filter((row) => row.highlight_type === 'cheapest').sort((a, b) => a.fare_inr - b.fare_inr)[0];
  const highest = flights.filter((row) => row.highlight_type === 'highest').sort((a, b) => b.fare_inr - a.fare_inr)[0];

  const fareCtx = recommendations?.fare_context;
  const deal = recommendations?.deal_check;
  const book = recommendations?.book_or_wait;

  return (
    <div className="page-content">
      <section className="welcome">
        <div>
          <span className="eyebrow">DOMESTIC ECONOMY AIRFARE INTELLIGENCE</span>
          <h1>Track Indian Flight Fares</h1>
          <p>Explore fare trends, cheapest dates, flight alternatives, customer recommendations, and carbon estimates from Embedded Java H2.</p>
        </div>
        <div className="welcome-plane">✈</div>
      </section>

      {airfareIndex?.latest && (
        <section className="kpi-strip">
          <div className="kpi-tile">
            <span>BHARATAIR COMPOSITE INDEX</span>
            <strong>{airfareIndex.latest.index_value}</strong>
            <small>
              Base {airfareIndex.base_date} = 100 · {airfareIndex.daily_change >= 0 ? `+${airfareIndex.daily_change}` : airfareIndex.daily_change} vs prev day
            </small>
          </div>
          <div className="kpi-tile">
            <span>WEIGHTED MARKET FARE</span>
            <strong>{inr(airfareIndex.latest.weighted_avg_fare_inr)}</strong>
            <small>{airfareIndex.latest.active_routes}/{airfareIndex.latest.total_basket_routes} basket routes active</small>
          </div>
          <div className="kpi-tile">
            <span>ROUTES &amp; FLIGHTS IN H2 DB</span>
            <strong>{airfareIndex.data_freshness?.total_routes_in_db ?? '—'} routes</strong>
            <small>{(airfareIndex.data_freshness?.total_flights_observed || 0).toLocaleString('en-IN')} flights observed</small>
          </div>
          <div className="kpi-tile">
            <span>DATASET WINDOW (HISTORICAL)</span>
            <strong>{airfareIndex.data_freshness?.earliest_departure_date} → {airfareIndex.data_freshness?.latest_departure_date}</strong>
            <small>Calculated live from Embedded Java H2</small>
          </div>
        </section>
      )}

      <section className="route-search">
        <div className="route-field">
          <label>ORIGIN AIRPORT</label>
          <select value={origin} onChange={(event) => setOrigin(event.target.value)}>
            {options.map((airport) => <option key={airport.code} value={airport.code}>{airport.code} — {airport.name}</option>)}
          </select>
        </div>
        <button className="swap-button" title="Swap airports" onClick={() => { setOrigin(destination); setDestination(origin); }}><ArrowLeftRight size={18} /></button>
        <div className="route-field">
          <label>DESTINATION AIRPORT</label>
          <select value={destination} onChange={(event) => setDestination(event.target.value)}>
            {options.map((airport) => <option key={airport.code} value={airport.code}>{airport.code} — {airport.name}</option>)}
          </select>
        </div>
        <div className="route-field fare-input-field">
          <label>LIVE QUOTE TO CHECK (OPTIONAL ₹)</label>
          <input
            className="fare-input"
            type="number"
            min="1"
            placeholder="e.g. 6500 (uses DB fare if blank)"
            value={quotedFare}
            onChange={(event) => setQuotedFare(event.target.value)}
          />
        </div>
        <button className="search-button" onClick={onSearch} disabled={loading}>
          <Search size={17} /> {loading ? 'Loading...' : 'Analyze Route'}
        </button>
      </section>

      <section className="home-grid">
        <div className="calendar-panel">
          <div className="section-heading"><div><h3>Travel Date Snapshot</h3><p>Choose a date in your H2 database</p></div><CalendarDays size={20} /></div>
          <input className="date-input" type="date" value={date} onChange={(event) => setDate(event.target.value)} />
          {selected ? (
            <p className="helper-text">
              {selected.date} ({selected.weekday}) · {selected.flight_count} flights · Mean <strong>{inr(selected.mean_inr)}</strong> · Min {inr(selected.min_inr)} – Max {inr(selected.max_inr)}
            </p>
          ) : (
            <p className="helper-text">No records for this route on the selected date.</p>
          )}
        </div>
        <div className="carbon-card">
          <div className="carbon-icon"><Leaf size={24} /></div>
          <div>
            <h3>Lowest Carbon Option</h3>
            {lowestCarbon ? (
              <>
                <strong>{lowestCarbon.co2_kg} kg CO₂</strong>
                <p>{lowestCarbon.airline} · {lowestCarbon.flight_number} · {inr(lowestCarbon.fare_inr)}</p>
              </>
            ) : (
              <p>CO₂ values are not available for this route.</p>
            )}
          </div>
        </div>
      </section>

      {recommendations && (
        <section className="recommendations-grid">
          <div className="rec-card">
            <div className="rec-header">
              <div className="rec-title-wrap">
                <Tag size={18} />
                <h3>Is This a Good Deal?</h3>
              </div>
              <span className={`rec-badge ${BADGE_CLASS[deal?.recommendation] || 'badge-muted'}`}>
                {deal?.recommendation || 'Not Enough Data'}
              </span>
            </div>

            <p className="source-pill">
              {fareCtx?.is_live_airline_quote ? 'LIVE USER-ENTERED QUOTE' : 'HISTORICAL DATASET SNAPSHOT (NOT LIVE)'}
              {' · '}
              {fareCtx?.fare_type_label}
            </p>

            <div className="rec-metrics">
              <div>
                <span>Current Fare</span>
                <strong>{inr(deal?.current_fare_inr)}</strong>
              </div>
              <div>
                <span>Typical Historical Fare</span>
                <strong>{inr(deal?.typical_fare_inr)}</strong>
              </div>
              <div>
                <span>Difference</span>
                <strong>
                  {deal?.percentage_difference == null
                    ? '—'
                    : `${deal.percentage_difference > 0 ? '+' : ''}${deal.percentage_difference}%`}
                </strong>
              </div>
            </div>

            <div className="rec-meta">
              <p><strong>Comparison Period:</strong> {deal?.comparison_period || '—'}</p>
              <p><strong>Scope:</strong> {deal?.comparison_scope || '—'}</p>
              <p><strong>Observations:</strong> {deal?.observation_days ?? 0} days · {deal?.observation_flights ?? 0} flights</p>
              {deal?.metric_used && <p><strong>Benchmark:</strong> {deal.metric_used}</p>}
            </div>
          </div>

          <div className="rec-card">
            <div className="rec-header">
              <div className="rec-title-wrap">
                <Clock size={18} />
                <h3>Smart Book Now or Wait</h3>
              </div>
              <span className={`rec-badge ${BADGE_CLASS[book?.recommendation] || 'badge-muted'}`}>
                {book?.display_message === 'Not enough data to recommend.' ? 'Insufficient Data' : (book?.recommendation || 'Price Uncertain')}
              </span>
            </div>

            {book?.display_message === 'Not enough data to recommend.' ? (
              <p className="insufficient-banner">Not enough data to recommend.</p>
            ) : null}

            <div className="rec-metrics">
              <div>
                <span>Current Fare</span>
                <strong>{inr(book?.current_fare_inr)}</strong>
              </div>
              <div>
                <span>Typical Fare</span>
                <strong>{inr(book?.typical_fare_inr)}</strong>
              </div>
              <div>
                <span>Historical Range</span>
                <strong>
                  {book?.historical_range
                    ? `${inr(book.historical_range.min_inr)} – ${inr(book.historical_range.max_inr)}`
                    : '—'}
                </strong>
              </div>
            </div>

            <div className="rec-meta">
              <p>
                <strong>Confidence:</strong>{' '}
                <span className={`rec-badge inline-badge ${BADGE_CLASS[book?.confidence] || 'badge-muted'}`}>
                  {book?.confidence || 'Low'}
                </span>
                {book?.observation_days != null ? ` (${book.observation_days} days · ${book.observation_flights} flights)` : ''}
              </p>
              <p><strong>Reason:</strong> {book?.reason}</p>
              <p className="rec-disclaimer">{book?.disclaimer}</p>
            </div>
          </div>
        </section>
      )}

      {cheapestDates && (
        <section className="finder-card">
          <div className="finder-header">
            <div className="rec-title-wrap">
              <CalendarRange size={19} />
              <div>
                <h3>Cheapest Date Finder ({origin} → {destination})</h3>
                <p className="finder-sub">{cheapestDates.data_label}</p>
              </div>
            </div>
            <div className="range-controls">
              <label>
                <span>FROM</span>
                <input
                  type="date"
                  value={rangeStart}
                  min={cheapestDates.available_range?.start_date}
                  max={cheapestDates.available_range?.end_date}
                  onChange={(e) => onRangeChange(e.target.value, rangeEnd)}
                />
              </label>
              <label>
                <span>TO</span>
                <input
                  type="date"
                  value={rangeEnd}
                  min={cheapestDates.available_range?.start_date}
                  max={cheapestDates.available_range?.end_date}
                  onChange={(e) => onRangeChange(rangeStart, e.target.value)}
                />
              </label>
            </div>
          </div>

          {cheapestDates.cheapest_date ? (
            <>
              <div className="finder-summary">
                <div className="finder-stat">
                  <span>CHEAPEST DATE IN RANGE</span>
                  <strong>{cheapestDates.cheapest_date.date} ({cheapestDates.cheapest_date.weekday})</strong>
                  <small>{inr(cheapestDates.cheapest_date.fare_inr)} · {cheapestDates.cheapest_date.airline || 'Multiple airlines'} (historical estimate)</small>
                </div>
                <div className="finder-stat">
                  <span>SELECTED DATE ({cheapestDates.selected_date})</span>
                  <strong>{inr(cheapestDates.selected_fare_inr)}</strong>
                  <small>Click any date tile below to compare</small>
                </div>
                <div className="finder-stat">
                  <span>POTENTIAL SAVINGS VS SELECTED</span>
                  <strong>{cheapestDates.potential_savings_inr != null ? inr(cheapestDates.potential_savings_inr) : '—'}</strong>
                  <small>
                    {cheapestDates.potential_savings_pct != null
                      ? `${cheapestDates.potential_savings_pct}% lower than selected date`
                      : 'Select a date with recorded fares'}
                  </small>
                </div>
              </div>

              {cheapestDates.other_low_price_dates?.length > 0 && (
                <p className="low-dates-line">
                  <strong>Other low-price dates:</strong>{' '}
                  {cheapestDates.other_low_price_dates.map((d) => `${d.date} (${inr(d.fare_inr)})`).join(' · ')}
                </p>
              )}

              <div className="date-grid">
                {cheapestDates.calendar_dates.map((cell) => (
                  <button
                    key={cell.date}
                    type="button"
                    onClick={() => setDate(cell.date)}
                    className={`date-tile ${cell.is_cheapest ? 'tile-cheapest' : ''} ${cell.is_selected ? 'tile-selected' : ''} ${cell.fare_inr == null ? 'tile-empty' : ''}`}
                  >
                    <div className="tile-top">
                      <span>{cell.date.slice(5)} · {cell.weekday}</span>
                      {cell.is_cheapest && <em className="tile-tag">Cheapest</em>}
                      {!cell.is_cheapest && cell.is_low_price && cell.fare_inr != null && <em className="tile-tag tile-tag-low">Low</em>}
                    </div>
                    <strong className="tile-fare">{cell.fare_inr != null ? inr(cell.fare_inr) : 'No flights'}</strong>
                    <span className="tile-meta">
                      {cell.fare_inr != null
                        ? `${cell.flight_count} flights${cell.airline ? ` · ${cell.airline}` : ''}`
                        : '0 direct flights'}
                    </span>
                    {cell.savings_vs_selected_inr > 0 && (
                      <span className="tile-save">Save {inr(cell.savings_vs_selected_inr)}</span>
                    )}
                  </button>
                ))}
              </div>
            </>
          ) : (
            <p className="demo-note">No valid historical fares found inside the selected date range.</p>
          )}
        </section>
      )}

      {alternatives && (
        <section className="table-card alternatives-card">
          <div className="finder-header">
            <div className="rec-title-wrap">
              <Sparkles size={18} />
              <div>
                <h3>Smart Flight Alternatives ({origin} → {destination})</h3>
                <p className="finder-sub">
                  {alternatives.data_label} Comparing against {inr(alternatives.reference_fare_inr)}
                  {alternatives.reference_source === 'user_input' ? ' (your live quote)' : ` (recorded fare on ${alternatives.travel_date})`}.
                </p>
              </div>
            </div>
            <span className="chart-tag">{alternatives.alternatives.length} option(s)</span>
          </div>

          {alternatives.alternatives.length ? (
            <div className="table-scroll">
              <table>
                <thead>
                  <tr>
                    <th>Option Type</th>
                    <th>Airline & Flight</th>
                    <th>Travel Date</th>
                    <th>Departure</th>
                    <th>Fare</th>
                    <th>Difference</th>
                    <th>Potential Savings</th>
                    <th>Data Status</th>
                  </tr>
                </thead>
                <tbody>
                  {alternatives.alternatives.map((alt, idx) => (
                    <tr key={`${alt.travel_date}-${alt.flight_number}-${idx}`}>
                      <td>{alt.alternative_type}</td>
                      <td>{alt.airline} · {alt.flight_number}</td>
                      <td>{alt.travel_date} ({alt.weekday})</td>
                      <td>{alt.departure_time ? alt.departure_time.slice(11, 16) : '—'}</td>
                      <td><strong>{inr(alt.fare_inr)}</strong></td>
                      <td className="diff-good">{inr(alt.price_difference_inr)}</td>
                      <td className="diff-good">{inr(alt.potential_savings_inr)} ({alt.potential_savings_pct}%)</td>
                      <td><span className="rec-badge badge-muted inline-badge">Historical</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : (
            <p className="helper-text">{alternatives.message}</p>
          )}
        </section>
      )}

      <section className="chart-container">
        <div className="chart-title"><div><h3>Fare Trend: {origin} → {destination}</h3><p>Daily minimum, mean, and maximum fares (INR)</p></div><span className="chart-tag">{historyData.length} days</span></div>
        {historyData.length ? (
          <div className="chart">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={historyData}>
                <defs><linearGradient id="meanFill" x1="0" y1="0" x2="0" y2="1"><stop offset="5%" stopColor="#4f46e5" stopOpacity={0.25} /><stop offset="95%" stopColor="#4f46e5" stopOpacity={0.02} /></linearGradient></defs>
                <CartesianGrid strokeDasharray="3 3" stroke="#edf0f5" /><XAxis dataKey="shortDate" /><YAxis tickFormatter={(value) => `₹${value}`} /><Tooltip formatter={inr} /><Legend />
                <Area type="monotone" dataKey="max_inr" name="Max Fare" stroke="#ef4444" fill="none" strokeDasharray="4 4" />
                <Area type="monotone" dataKey="mean_inr" name="Mean Fare" stroke="#4f46e5" fill="url(#meanFill)" strokeWidth={3} />
                <Area type="monotone" dataKey="min_inr" name="Min Fare" stroke="#10b981" fill="none" />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        ) : (
          <p className="demo-note">No fare history for {origin} → {destination} in database.</p>
        )}
      </section>

      <section className="bottom-cards">
        <div className="mini-card"><span>CHEAPEST RECORDED FARE</span><h2>{cheapest ? inr(cheapest.fare_inr) : '—'}</h2><p>{cheapest ? `${cheapest.airline} · ${cheapest.flight_number} · ${cheapest.departure_date}` : 'No cheapest-flight record available.'}</p></div>
        <div className="mini-card"><span>HIGHEST RECORDED FARE</span><h2>{highest ? inr(highest.fare_inr) : '—'}</h2><p>{highest ? `${highest.airline} · ${highest.flight_number} · ${highest.departure_date}` : 'No highest-flight record available.'}</p></div>
      </section>
    </div>
  );
}