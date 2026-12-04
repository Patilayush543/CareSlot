import React, { useEffect, useState } from 'react';
import { authHeaders, requestJson } from '../utils/api';

const knownLabels = {
  totalAppointments: 'Total appointments', appointments: 'Appointments',
  totalProviders: 'Providers', providers: 'Providers', totalPatients: 'Patients',
  patients: 'Patients', bookingsToday: 'Bookings today', today: 'Bookings today',
  cancellationRate: 'Cancellation rate', utilization: 'Utilization'
};

function metricsFrom(data) {
  const source = [data?.metrics, data?.analytics, data?.data, data]
    .find(value => value && typeof value === 'object' && !Array.isArray(value));
  if (!source || typeof source !== 'object') return [];
  return Object.entries(source).filter(([, value]) => ['string', 'number'].includes(typeof value))
    .slice(0, 8).map(([key, value]) => ({
      key,
      label: knownLabels[key] || key.replace(/([A-Z])/g, ' $1').replace(/^./, char => char.toUpperCase()),
      value: /rate|utilization/i.test(key) && typeof value === 'number' ? `${value}%` : value
    }));
}

export default function AdminMetricsDashboard({ api, token, providers = [] }) {
  const [analytics, setAnalytics] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    requestJson(`${api}/admin/analytics`, { headers: authHeaders(token) })
      .then(data => { if (active) setAnalytics(data); })
      .catch(issue => { if (active) setError(issue.message || 'Could not load admin metrics.'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [api, token]);

  return <section className="feature-card metrics-card">
    <div className="feature-heading"><div><p className="eyebrow">ADMIN ANALYTICS</p><h3>Clinic at a glance</h3></div><span className="metrics-mark">▦</span></div>
    {loading && <p className="feature-muted">Loading clinic metrics…</p>}
    {error && <div className="alert error" role="alert">{error}</div>}
    {!loading && !error && analytics && <>
      <div className="metrics-grid">
        {metricsFrom(analytics).map(metric => <div className="metric-tile" key={metric.key}><b>{metric.value}</b><span>{metric.label}</span></div>)}
      </div>
      <div className="analytics-breakdown">
        <div><h4>Doctor slot utilization</h4>
          {Object.entries(analytics.utilizationPercentByProvider || {}).map(([providerId, value]) => {
            const provider = providers.find(item => String(item.id) === providerId);
            return <div className="utilization-row" key={providerId}><span>{provider?.name || providerId}</span><div><i style={{ width: `${Math.min(100, Number(value))}%` }}/></div><b>{value}%</b></div>;
          })}
        </div>
        <div><h4>Peak booking hours</h4><div className="peak-hours">
          {Object.entries(analytics.peakBookingHours || {}).sort(([a], [b]) => a.localeCompare(b)).map(([hour, count]) =>
            <div className="peak-hour" key={hour} title={`${count} booking(s) at ${hour}`}><i style={{ height: `${Math.max(4, Number(count) * 12)}px` }}/><span>{hour.slice(0, 2)}</span></div>)}
        </div></div>
      </div>
    </>}
    {!loading && !error && !analytics && <p className="feature-muted">No clinic metrics were returned.</p>}
  </section>;
}
