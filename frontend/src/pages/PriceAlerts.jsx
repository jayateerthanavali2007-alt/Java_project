import { useEffect, useState } from 'react';
import { Bell, CheckCircle2, PauseCircle, PlayCircle, RefreshCw, Trash2 } from 'lucide-react';
import { checkAlertsNow, createAlert, deleteAlert, getAlerts, toggleAlert } from '../services/api.js';

const inr = (value) => value == null || !Number.isFinite(Number(value))
  ? '—' : `₹${Math.round(Number(value)).toLocaleString('en-IN')}`;

export default function PriceAlerts({ airports = [], defaultOrigin = 'BLR', defaultDestination = 'DEL', defaultDate = '' }) {
  const options = airports.length ? airports : [{ code: 'BLR', name: 'Bengaluru' }, { code: 'DEL', name: 'New Delhi' }];
  const [origin, setOrigin] = useState(defaultOrigin);
  const [destination, setDestination] = useState(defaultDestination);
  const [travelDate, setTravelDate] = useState(defaultDate || '2026-12-09');
  const [email, setEmail] = useState('');
  const [alertType, setAlertType] = useState('target_fare');
  const [threshold, setThreshold] = useState('10000');
  const [alerts, setAlerts] = useState([]);
  const [statusMsg, setStatusMsg] = useState('');
  const [errorMsg, setErrorMsg] = useState('');
  const [checkSummary, setCheckSummary] = useState(null);

  async function loadAlerts() {
    try {
      const list = await getAlerts();
      setAlerts(list);
    } catch (err) {
      setErrorMsg(`Could not load alerts: ${err.message}`);
    }
  }

  useEffect(() => {
    loadAlerts();
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    setErrorMsg('');
    setStatusMsg('');
    try {
      const payload = {
        customer_email: email,
        origin_code: origin,
        destination_code: destination,
        travel_date: travelDate,
        alert_type: alertType,
        target_fare_inr: alertType === 'target_fare' ? Math.round(Number(threshold)) : null,
        percent_drop: alertType === 'percent_drop' ? Number(threshold) : null,
      };
      await createAlert(payload);
      setStatusMsg(`Saved price alert for ${origin} → ${destination} on ${travelDate}.`);
      await loadAlerts();
    } catch (err) {
      setErrorMsg(err.message);
    }
  }

  async function handleToggle(alert) {
    setErrorMsg('');
    try {
      await toggleAlert(alert.alert_id, !alert.is_active);
      await loadAlerts();
    } catch (err) {
      setErrorMsg(err.message);
    }
  }

  async function handleDelete(alertId) {
    setErrorMsg('');
    try {
      await deleteAlert(alertId);
      setStatusMsg(`Deleted alert #${alertId}.`);
      await loadAlerts();
    } catch (err) {
      setErrorMsg(err.message);
    }
  }

  async function handleRunCheck() {
    setErrorMsg('');
    setStatusMsg('');
    try {
      const result = await checkAlertsNow();
      setCheckSummary(result);
      await loadAlerts();
    } catch (err) {
      setErrorMsg(`Alert check failed: ${err.message}`);
    }
  }

  return (
    <div className="page-content">
      <div className="page-heading">
        <div>
          <h1>Price Drop Notifications</h1>
          <p className="page-subtitle">
            Create route & travel-date alerts stored in Embedded Java H2. Alerts are evaluated on demand or when the scheduled Spring Boot job (<code>AlertScheduler</code>) runs—even when this website is closed.
          </p>
        </div>
        <button className="search-button" onClick={handleRunCheck} style={{ marginTop: 0 }}>
          <RefreshCw size={16} /> Check Alerts Now
        </button>
      </div>

      <p className="source-pill">
        <strong>User Identification:</strong> Alerts are scoped to your browser&apos;s local client token + your email address (no login required).
        {' · '}
        <strong>Note:</strong> Historical data alone does not trigger future drops until new scraper runs collect updated fares.
      </p>

      {errorMsg && <div className="status-message status-error" style={{ margin: '0 0 16px' }}>{errorMsg}</div>}
      {statusMsg && <div className="status-message" style={{ margin: '0 0 16px' }}>{statusMsg}</div>}

      {checkSummary && (
        <div className="insight-card" style={{ margin: '0 0 20px' }}>
          <span>LATEST BACKEND ALERT CHECK ({checkSummary.checked_at})</span>
          <p style={{ margin: '8px 0 0', fontSize: 13 }}>
            Checked: <strong>{checkSummary.alerts_checked}</strong> · Triggered: <strong>{checkSummary.triggered}</strong> ·
            Sent: <strong>{checkSummary.notifications_sent}</strong> · Failed (SMTP/config): <strong>{checkSummary.notifications_failed}</strong> ·
            Duplicates skipped: <strong>{checkSummary.duplicates_skipped}</strong>
          </p>
        </div>
      )}

      <form className="finder-card alert-form" onSubmit={handleCreate}>
        <div className="rec-header">
          <div className="rec-title-wrap"><Bell size={18} /><h3>Create Price Alert</h3></div>
        </div>
        <div className="alert-form-grid">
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
            <input className="fare-input" type="date" required value={travelDate} onChange={(e) => setTravelDate(e.target.value)} />
          </div>
          <div className="route-field">
            <label>EMAIL FOR NOTIFICATION</label>
            <input className="fare-input" type="email" required placeholder="you@example.com" value={email} onChange={(e) => setEmail(e.target.value)} />
          </div>
          <div className="route-field">
            <label>ALERT CONDITION</label>
            <select value={alertType} onChange={(e) => setAlertType(e.target.value)}>
              <option value="target_fare">Target Fare (₹ or lower)</option>
              <option value="percent_drop">Percentage Drop (% or more)</option>
            </select>
          </div>
          <div className="route-field">
            <label>{alertType === 'target_fare' ? 'TARGET FARE (₹)' : 'DROP PERCENTAGE (%)'}</label>
            <input
              className="fare-input"
              type="number"
              min="1"
              max={alertType === 'percent_drop' ? '95' : undefined}
              required
              value={threshold}
              onChange={(e) => setThreshold(e.target.value)}
            />
          </div>
        </div>
        <button className="search-button" type="submit" style={{ marginTop: 16 }}>
          <CheckCircle2 size={16} /> Save Price Alert
        </button>
      </form>

      <section className="table-card">
        <h3>Saved Alerts ({alerts.length})</h3>
        <div className="table-scroll">
          <table>
            <thead>
              <tr>
                <th>Route</th>
                <th>Travel Date</th>
                <th>Condition</th>
                <th>Baseline / Last Fare</th>
                <th>Email</th>
                <th>Status</th>
                <th>Last Notified</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {alerts.map((alert) => (
                <tr key={alert.alert_id}>
                  <td><strong>{alert.route_code}</strong></td>
                  <td>{alert.travel_date}</td>
                  <td>
                    {alert.alert_type === 'target_fare'
                      ? `<= ${inr(alert.target_fare_inr)}`
                      : `>= ${alert.percent_drop}% drop`}
                  </td>
                  <td>{inr(alert.baseline_fare_inr)} / {inr(alert.last_observed_fare_inr)}</td>
                  <td>{alert.customer_email}</td>
                  <td>
                    <span className={`rec-badge inline-badge ${
                      alert.notification_status === 'sent' ? 'badge-good'
                        : alert.notification_status === 'failed' ? 'badge-warn'
                          : alert.is_active ? 'badge-neutral' : 'badge-muted'
                    }`}>
                      {alert.is_active ? alert.notification_status : 'inactive'}
                    </span>
                  </td>
                  <td>{alert.last_notified_at ? alert.last_notified_at.slice(0, 16).replace('T', ' ') : '—'}</td>
                  <td>
                    <div className="action-btns">
                      <button type="button" className="icon-btn" title={alert.is_active ? 'Pause' : 'Activate'} onClick={() => handleToggle(alert)}>
                        {alert.is_active ? <PauseCircle size={16} /> : <PlayCircle size={16} />}
                      </button>
                      <button type="button" className="icon-btn icon-btn-del" title="Delete" onClick={() => handleDelete(alert.alert_id)}>
                        <Trash2 size={16} />
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
              {!alerts.length && (
                <tr><td colSpan="8">No alerts saved for this browser yet. Create one above to monitor a route.</td></tr>
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
