import { useEffect, useState } from 'react';
import Sidebar from './components/Sidebar.jsx';
import Home from './pages/Home.jsx';
import PriceHistory from './pages/PriceHistory.jsx';
import CarbonAnalytics from './pages/CarbonAnalytics.jsx';
import DataInsights from './pages/DataInsights.jsx';
import PriceAlerts from './pages/PriceAlerts.jsx';
import TravelAdvisor from './pages/TravelAdvisor.jsx';
import RouteMap from './pages/RouteMap.jsx';
import {
  getAirfareIndex,
  getApiBaseUrl,
  getAvailableAirports,
  getAvailableRoutes,
  getCarbonData,
  getCheapestDates,
  getCheapestDay,
  getFlightAlternatives,
  getRouteHistory,
  getRouteRecommendations,
  getSummary,
} from './services/api.js';

export default function App() {
  const [activeTab, setActiveTab] = useState('Home');
  const [airports, setAirports] = useState([]);
  const [origin, setOrigin] = useState('BLR');
  const [destination, setDestination] = useState('DEL');
  const [date, setDate] = useState('');
  const [rangeStart, setRangeStart] = useState('');
  const [rangeEnd, setRangeEnd] = useState('');
  const [quotedFare, setQuotedFare] = useState('');
  const [airfareIndex, setAirfareIndex] = useState(null);
  const [historyData, setHistoryData] = useState([]);
  const [dayData, setDayData] = useState([]);
  const [flights, setFlights] = useState([]);
  const [summary, setSummary] = useState(null);
  const [recommendations, setRecommendations] = useState(null);
  const [cheapestDates, setCheapestDates] = useState(null);
  const [alternatives, setAlternatives] = useState(null);
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState('');
  const [errorMessage, setErrorMessage] = useState('');

  async function searchRoute(
    from = origin,
    to = destination,
    targetDate = date,
    customFare = quotedFare,
    start = rangeStart,
    end = rangeEnd,
  ) {
    if (from === to) {
      setMessage('Choose two different airports.');
      return;
    }
    setLoading(true);
    setErrorMessage('');
    try {
      const [history, days, carbon, stats] = await Promise.all([
        getRouteHistory(from, to),
        getCheapestDay(from, to),
        getCarbonData(from, to),
        getSummary(from, to),
      ]);
      setHistoryData(history);
      setDayData(days);
      setFlights(carbon);
      setSummary(stats);

      const resolvedDate = history.some((row) => row.date === targetDate)
        ? targetDate
        : (history[0]?.date || '');
      if (resolvedDate !== date) setDate(resolvedDate);

      const firstAvail = history[0]?.date || '';
      const lastAvail = history[history.length - 1]?.date || '';
      const resolvedStart = start && start >= firstAvail && start <= lastAvail ? start : firstAvail;
      const resolvedEnd = end && end >= firstAvail && end <= lastAvail ? end : lastAvail;
      if (resolvedStart !== rangeStart) setRangeStart(resolvedStart);
      if (resolvedEnd !== rangeEnd) setRangeEnd(resolvedEnd);

      if (history.length) {
        const [recs, cheapDates, alts] = await Promise.all([
          getRouteRecommendations(from, to, resolvedDate, customFare),
          getCheapestDates(from, to, resolvedStart, resolvedEnd, resolvedDate),
          getFlightAlternatives(from, to, resolvedDate, customFare),
        ]);
        setRecommendations(recs);
        setCheapestDates(cheapDates);
        setAlternatives(alts);
        setMessage(`Loaded ${history.length} days of Embedded Java H2 data for ${from} → ${to}.`);
      } else {
        setRecommendations(null);
        setCheapestDates(null);
        setAlternatives(null);
        setMessage(`No database records found for ${from} → ${to}.`);
      }
    } catch (err) {
      setRecommendations(null);
      setCheapestDates(null);
      setAlternatives(null);
      setErrorMessage(`Backend API error (${getApiBaseUrl()}): ${err.message}`);
      setMessage('');
    } finally {
      setLoading(false);
    }
  }

  async function refreshDateInsights(
    targetDate = date,
    customFare = quotedFare,
    start = rangeStart,
    end = rangeEnd,
  ) {
    if (origin === destination) return;
    setErrorMessage('');
    try {
      const [recs, cheapDates, alts] = await Promise.all([
        getRouteRecommendations(origin, destination, targetDate, customFare),
        getCheapestDates(origin, destination, start, end, targetDate),
        getFlightAlternatives(origin, destination, targetDate, customFare),
      ]);
      setRecommendations(recs);
      setCheapestDates(cheapDates);
      setAlternatives(alts);
    } catch (err) {
      setErrorMessage(`Analytics error (${getApiBaseUrl()}): ${err.message}`);
    }
  }

  useEffect(() => {
    async function initialize() {
      try {
        const [airportList, routeList, idxData] = await Promise.all([
          getAvailableAirports(),
          getAvailableRoutes(),
          getAirfareIndex().catch(() => null),
        ]);
        setAirports(airportList);
        if (idxData) setAirfareIndex(idxData);
        if (routeList.length && !routeList.some((route) => route.origin_code === 'BLR' && route.destination_code === 'DEL')) {
          setOrigin(routeList[0].origin_code);
          setDestination(routeList[0].destination_code);
        }
      } catch (err) {
        setErrorMessage(`Could not connect to Spring Boot backend (${getApiBaseUrl()}): ${err.message}`);
      }
    }
    initialize();
  }, []);

  useEffect(() => {
    searchRoute(origin, destination);
  }, [origin, destination]);

  const handleDateChange = (nextDate) => {
    setDate(nextDate);
    refreshDateInsights(nextDate, quotedFare, rangeStart, rangeEnd);
  };

  const handleRangeChange = (nextStart, nextEnd) => {
    setRangeStart(nextStart);
    setRangeEnd(nextEnd);
    refreshDateInsights(date, quotedFare, nextStart, nextEnd);
  };

  const titles = {
    Home: 'BharatAir Index',
    'Route Map': 'Interactive India Route Map',
    'Price History': 'Price History',
    'Carbon Analytics': 'Carbon Analytics',
    'Data Insights': 'Data Insights',
    'Price Alerts': 'Price Drop Notifications',
    'AI Advisor': 'BharatAir AI Travel Advisor',
  };

  return (
    <div className="app-layout">
      <Sidebar activeTab={activeTab} setActiveTab={setActiveTab} />
      <main className="main-area">
        <header className="topbar">
          <div>
            <span className="topbar-label">BHARATAIR INDEX · SIH26056</span>
            <h2>{titles[activeTab]}</h2>
          </div>
          <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
            {loading && <span className="loading-pill">Loading live data...</span>}
            <span className="topbar-badge">India · Economy · {origin} → {destination}</span>
          </div>
        </header>
        {errorMessage && <div className="status-message status-error">{errorMessage}</div>}
        {message && <div className="status-message">{message}</div>}
        {activeTab === 'Home' && (
          <Home
            origin={origin}
            destination={destination}
            setOrigin={setOrigin}
            setDestination={setDestination}
            date={date}
            setDate={handleDateChange}
            rangeStart={rangeStart}
            rangeEnd={rangeEnd}
            onRangeChange={handleRangeChange}
            quotedFare={quotedFare}
            setQuotedFare={setQuotedFare}
            onSearch={() => searchRoute(origin, destination, date, quotedFare, rangeStart, rangeEnd)}
            airfareIndex={airfareIndex}
            historyData={historyData}
            flights={flights}
            airports={airports}
            recommendations={recommendations}
            cheapestDates={cheapestDates}
            alternatives={alternatives}
            loading={loading}
          />
        )}
        {activeTab === 'Route Map' && (
          <RouteMap
            defaultOrigin={origin}
            defaultDestination={destination}
            onAnalyzeRoute={(from, to) => {
              setOrigin(from);
              setDestination(to);
              setActiveTab('Home');
            }}
          />
        )}
        {activeTab === 'Price History' && <PriceHistory data={dayData} historyData={historyData} routeCode={`${origin} → ${destination}`} />}
        {activeTab === 'Carbon Analytics' && <CarbonAnalytics flights={flights} routeCode={`${origin} → ${destination}`} />}
        {activeTab === 'Data Insights' && <DataInsights summary={summary} />}
        {activeTab === 'Price Alerts' && (
          <PriceAlerts
            airports={airports}
            defaultOrigin={origin}
            defaultDestination={destination}
            defaultDate={date}
          />
        )}
        {activeTab === 'AI Advisor' && (
          <TravelAdvisor
            airports={airports}
            defaultOrigin={origin}
            defaultDestination={destination}
            defaultDate={date}
            defaultStart={rangeStart}
            defaultEnd={rangeEnd}
          />
        )}
      </main>
    </div>
  );
}