import { BarChart3, Bell, Bot, LayoutDashboard, Leaf, Map, Plane, TrendingUp } from 'lucide-react';

const items = [
  { id: 'Home', label: 'Home', Icon: LayoutDashboard },
  { id: 'Route Map', label: 'Route Map', Icon: Map },
  { id: 'Price History', label: 'Price History', Icon: TrendingUp },
  { id: 'Carbon Analytics', label: 'Carbon Analytics', Icon: Leaf },
  { id: 'Data Insights', label: 'Data Insights', Icon: BarChart3 },
  { id: 'Price Alerts', label: 'Price Alerts', Icon: Bell },
  { id: 'AI Advisor', label: 'AI Travel Advisor', Icon: Bot },
];

export default function Sidebar({ activeTab, setActiveTab }) {
  return (
    <aside className="sidebar">
      <div className="brand"><Plane size={24} /> BharatAir</div>
      <p className="side-label">ANALYTICS</p>
      {items.map(({ id, label, Icon }) => (
        <button key={id} className={`nav-item ${activeTab === id ? 'active' : ''}`} onClick={() => setActiveTab(id)}>
          <Icon size={18} /><span>{label}</span>
        </button>
      ))}
      <div className="sidebar-bottom"><span className="status-dot" /> Live Spring Boot · Java H2</div>
    </aside>
  );
}