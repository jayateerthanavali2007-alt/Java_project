import { useState } from 'react';
import { Bot, Send, Sparkles } from 'lucide-react';
import { Area, AreaChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts';
import { askTravelAdvisor } from '../services/api.js';

const inr = (value) => value == null || !Number.isFinite(Number(value))
  ? '—' : `₹${Math.round(Number(value)).toLocaleString('en-IN')}`;

const DEMO_QUESTIONS = [
  'Should I book BLR to DEL now?',
  'Is this fare a good deal?',
  'Find the cheapest date in this range.',
  'Find a cheaper alternative within my budget.',
  'Explain why you recommend booking now.',
];

export default function TravelAdvisor({
  airports = [],
  defaultOrigin = 'BLR',
  defaultDestination = 'DEL',
  defaultDate = '',
  defaultStart = '',
  defaultEnd = '',
}) {
  const options = airports.length ? airports : [{ code: 'BLR', name: 'Bengaluru' }, { code: 'DEL', name: 'New Delhi' }];
  const [origin, setOrigin] = useState(defaultOrigin);
  const [destination, setDestination] = useState(defaultDestination);
  const [travelDate, setTravelDate] = useState(defaultDate || '2026-12-07');
  const [startDate, setStartDate] = useState(defaultStart || '2026-12-03');
  const [endDate, setEndDate] = useState(defaultEnd || '2026-12-13');
  const [budgetInr, setBudgetInr] = useState('10000');
  const [quotedFare, setQuotedFare] = useState('');
  const [question, setQuestion] = useState(DEMO_QUESTIONS[0]);
  const [result, setResult] = useState(null);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');

  async function runAdvisor(promptText) {
    const q = (promptText ?? question).trim();
    if (!q) return;
    setQuestion(q);
    setLoading(true);
    setErrorMsg('');
    try {
      const response = await askTravelAdvisor({
        question: q,
        origin,
        destination,
        travel_date: travelDate || null,
        start_date: startDate || null,
        end_date: endDate || null,
        budget_inr: budgetInr ? Math.round(Number(budgetInr)) : null,
        current_fare: quotedFare ? Math.round(Number(quotedFare)) : null,
      });
      setResult(response);
    } catch (err) {
      setErrorMsg(`Advisor error: ${err.message}`);
    } finally {
      setLoading(false);
    }
  }

  const deal = result?.supporting_data?.deal_check;
  const book = result?.supporting_data?.book_or_wait;
  const cheapest = result?.supporting_data?.cheapest_date;
  const alts = result?.supporting_data?.alternatives || [];
  const chartSeries = result?.supporting_data?.chart_series || [];

  return (
    <div className="page-content">
      <div className="page-heading">
        <div>
          <h1>BharatAir AI Travel Advisor</h1>
          <p className="page-subtitle">
            The Java Spring Boot backend computes all fare comparisons, ranges, and recommendations directly from Embedded Java H2. The AI layer only interprets your question and explains the verified database results.
          </p>
        </div>
      </div>

      <section className="finder-card">
        <div className="rec-header">
          <div className="rec-title-wrap"><Sparkles size={18} /><h3>Demo AI — Classroom Presentation Mode</h3></div>
          <span className="chart-tag">Click any question to query Embedded H2</span>
        </div>
        <div className="demo-pills">
          {DEMO_QUESTIONS.map((demoQ) => (
            <button key={demoQ} type="button" className="demo-pill-btn" onClick={() => runAdvisor(demoQ)} disabled={loading}>
              {demoQ}
            </button>
          ))}
        </div>

        <div className="alert-form-grid" style={{ marginTop: 16 }}>
          <div className="route-field">
            <label>ORIGIN</label>
            <select value={origin} onChange={(e) => setOrigin(e.target.value)}>
              {options.map((a) => <option key={a.code} value={a.code}>{a.code} — {a.name}</option>)}
            </select>
          </div>
          <div className="route-field">
            <label>DESTINATION</label>
            <select value={destination} onChange={(e) => setDestination(e.target.value)}>
              {options.map((a) => <option key={a.code} value={a.code}>{a.code} — {a.name}</option>)}
            </select>
          </div>
          <div className="route-field">
            <label>TRAVEL DATE</label>
            <input className="fare-input" type="date" value={travelDate} onChange={(e) => setTravelDate(e.target.value)} />
          </div>
          <div className="route-field">
            <label>RANGE START / END</label>
            <div style={{ display: 'flex', gap: 6 }}>
              <input className="fare-input" type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} />
              <input className="fare-input" type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} />
            </div>
          </div>
          <div className="route-field">
            <label>BUDGET (₹)</label>
            <input className="fare-input" type="number" min="1" placeholder="e.g. 10000" value={budgetInr} onChange={(e) => setBudgetInr(e.target.value)} />
          </div>
          <div className="route-field">
            <label>QUOTED FARE (OPTIONAL ₹)</label>
            <input className="fare-input" type="number" min="1" placeholder="Uses DB fare if blank" value={quotedFare} onChange={(e) => setQuotedFare(e.target.value)} />
          </div>
        </div>

        <div className="advisor-ask-row">
          <input
            className="fare-input"
            type="text"
            value={question}
            onChange={(e) => setQuestion(e.target.value)}
            placeholder="Ask a travel question (e.g., Is ₹5,500 a good fare for DEL-BOM?)"
          />
          <button type="button" className="search-button" style={{ marginTop: 0 }} onClick={() => runAdvisor(question)} disabled={loading}>
            <Send size={16} /> {loading ? 'Analyzing...' : 'Ask Advisor'}
          </button>
        </div>
      </section>

      {errorMsg && <div className="status-message status-error" style={{ margin: '0 0 18px' }}>{errorMsg}</div>}

      {result && (
        <>
          <section className="finder-card">
            <div className="rec-header">
              <div className="rec-title-wrap">
                <Bot size={20} />
                <h3>Advisor Response · {result.resolved_route} ({result.travel_date || 'No date'})</h3>
              </div>
              <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap' }}>
                <span className="rec-badge badge-neutral">{result.recommendation_summary.deal_recommendation}</span>
                <span className="rec-badge badge-good">{result.recommendation_summary.book_display_message}</span>
                <span className="rec-badge badge-muted">Confidence: {result.recommendation_summary.confidence}</span>
              </div>
            </div>

            <p className="source-pill">
              <strong>Data Period:</strong>{' '}
              {result.data_period ? `${result.data_period.start_date} to ${result.data_period.end_date}` : 'No records'}
              {' · '}
              <strong>Source:</strong> Historical Embedded Java H2 records (not live airline inventory)
              {' · '}
              <strong>Mode:</strong> {result.ai_used ? result.ai_provider : 'Deterministic Java Grounded Summary'}
            </p>

            <div className="advisor-answer-box">
              <p>{result.explanation}</p>
            </div>

            {result.setup_instructions && (
              <p className="demo-note" style={{ marginTop: 12 }}>
                <strong>AI Provider Status:</strong> {result.setup_instructions}
              </p>
            )}

            <div className="finder-summary" style={{ marginTop: 16, marginBottom: 0 }}>
              <div className="finder-stat">
                <span>EVALUATED FARE VS TYPICAL</span>
                <strong>{inr(deal?.current_fare_inr)} vs {inr(deal?.typical_fare_inr)}</strong>
                <small>{deal?.percentage_difference != null ? `${deal.percentage_difference > 0 ? '+' : ''}${deal.percentage_difference}%` : 'Insufficient baseline'}</small>
              </div>
              <div className="finder-stat">
                <span>HISTORICAL RANGE</span>
                <strong>{book?.historical_range ? `${inr(book.historical_range.min_inr)} – ${inr(book.historical_range.max_inr)}` : '—'}</strong>
                <small>{deal?.observation_days ?? 0} comparison days · {deal?.observation_flights ?? 0} flights</small>
              </div>
              <div className="finder-stat">
                <span>CHEAPEST DATE IN RANGE</span>
                <strong>{cheapest ? `${cheapest.date} · ${inr(cheapest.fare_inr)}` : '—'}</strong>
                <small>{cheapest ? `${cheapest.airline || ''} · Potential savings ${inr(result.supporting_data?.potential_savings_inr)}` : 'No cheapest date in range'}</small>
              </div>
            </div>
          </section>

          {alts.length > 0 && (
            <section className="table-card" style={{ marginBottom: 22 }}>
              <h3>Supporting Cheaper Alternatives Found in H2</h3>
              <div className="table-scroll">
                <table>
                  <thead>
                    <tr>
                      <th>Airline & Flight</th>
                      <th>Date</th>
                      <th>Fare</th>
                      <th>Savings</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    {alts.map((a, idx) => (
                      <tr key={`${a.travel_date}-${a.flight_number}-${idx}`}>
                        <td>{a.airline} · {a.flight_number}</td>
                        <td>{a.travel_date} ({a.weekday})</td>
                        <td><strong>{inr(a.fare_inr)}</strong></td>
                        <td className="diff-good">{inr(a.potential_savings_inr)} ({a.potential_savings_pct}%)</td>
                        <td><span className="rec-badge badge-muted inline-badge">Historical</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </section>
          )}

          {chartSeries.length > 0 && (
            <section className="chart-container">
              <div className="chart-title">
                <div><h3>Supporting Fare Trend: {result.resolved_route}</h3><p>Actual Embedded Java H2 daily min, mean, and max fares (INR)</p></div>
                <span className="chart-tag">{chartSeries.length} days</span>
              </div>
              <div className="chart">
                <ResponsiveContainer width="100%" height="100%">
                  <AreaChart data={chartSeries}>
                    <CartesianGrid strokeDasharray="3 3" stroke="#edf0f5" />
                    <XAxis dataKey="shortDate" />
                    <YAxis tickFormatter={(v) => `₹${v}`} />
                    <Tooltip formatter={inr} />
                    <Legend />
                    <Area type="monotone" dataKey="max_inr" name="Max Fare" stroke="#ef4444" fill="none" strokeDasharray="4 4" />
                    <Area type="monotone" dataKey="mean_inr" name="Mean Fare" stroke="#4f46e5" fill="#eef2ff" strokeWidth={2} />
                    <Area type="monotone" dataKey="min_inr" name="Min Fare" stroke="#10b981" fill="none" />
                  </AreaChart>
                </ResponsiveContainer>
              </div>
            </section>
          )}
        </>
      )}
    </div>
  );
}
