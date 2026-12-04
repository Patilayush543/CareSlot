import React, { useEffect, useState } from 'react';
import { authHeaders, listFromResponse, requestJson } from '../utils/api';

const DAY_START = 8 * 60;
const DAY_END = 20 * 60;

function minutes(value) {
  if (typeof value === 'number') return value;
  const [hour, minute] = String(value || '00:00').split(':').map(Number);
  return hour * 60 + minute;
}

function percent(value) {
  return Math.max(0, Math.min(100, ((value - DAY_START) / (DAY_END - DAY_START)) * 100));
}

export default function ProviderTimeline({
  api, token, displayName, appointments = [], slots = [], providerId, date, providers = [],
  isStaff = false, onProviderChange, onDateChange
}) {
  const [schedule, setSchedule] = useState([]);
  const [error, setError] = useState('');
  const provider = providers.find(item => String(item.id) === String(providerId));

  useEffect(() => {
    if (!api || !token || !providerId || !date) return undefined;
    const controller = new AbortController();
    const params = new URLSearchParams({ providerId, date });
    requestJson(`${api}/schedule?${params}`, { headers: authHeaders(token), signal: controller.signal })
      .then(data => setSchedule(listFromResponse(data, ['intervals', 'items', 'data'])))
      .catch(issue => {
        if (issue.name !== 'AbortError') setError(issue.message || 'Could not load the provider timeline.');
      });
    return () => controller.abort();
  }, [api, token, providerId, date]);

  const booked = appointments.filter(item =>
    String(item.providerId ?? item.provider?.id ?? '') === String(providerId) ||
    (!item.providerId && !item.provider?.id && item.providerName === provider?.name)
  ).filter(item => item.date === date);
  const scheduledItems = schedule.map(item => {
    const type = String(item.type || item.status || 'BOOKED').toUpperCase();
    const own = item.patientName === displayName;
    const kind = type === 'BLOCKED' ? 'blocked' : type === 'EMERGENCY' ? 'emergency' : own ? 'your-booking' : 'occupied';
    const endTime = item.intervalEndTime || item.endTime;
    return { startTime: item.startTime, endTime, kind, label: `${type === 'BLOCKED' ? 'Doctor break / blocked' : type === 'EMERGENCY' ? 'Emergency' : own ? 'Your booking' : 'Occupied'} ${item.startTime}–${endTime}` };
  });
  const knownIds = new Set(schedule.map(item => item.id));
  const fallbackBookings = booked.filter(item => !knownIds.has(item.id)).map(item => ({
    startTime: item.startTime, endTime: item.intervalEndTime || item.endTime,
    kind: item.patientName === displayName ? 'your-booking' : 'occupied',
    label: `Booking ${item.startTime}–${item.endTime}`
  }));
  const items = [
    ...scheduledItems,
    ...fallbackBookings,
    ...slots.map(item => ({ startTime: item.startTime, endTime: item.endTime, kind: 'available', label: `Available ${item.startTime}–${item.endTime}` }))
  ].map(item => {
    const start = minutes(item.startTime);
    const end = minutes(item.endTime);
    return { ...item, left: percent(start), width: Math.max(0.5, percent(end) - percent(start)) };
  }).filter(item => minutes(item.endTime) > DAY_START && minutes(item.startTime) < DAY_END);
  const ticks = [8, 10, 12, 14, 16, 18, 20];

  return <section className="feature-card timeline-card" aria-label="Provider day timeline">
    <div className="feature-heading"><div><p className="eyebrow">PROVIDER DAY</p><h3>{provider?.name || 'Provider'} · {date}</h3></div>
      <span className="timeline-legend"><i className="legend-your" /> Your booking <i className="legend-occupied" /> Occupied <i className="legend-blocked" /> Blocked <i className="legend-emergency" /> Emergency</span></div>
    {isStaff && <div className="timeline-controls">
      <label>Provider<select value={providerId} onChange={event => onProviderChange(event.target.value)}>{providers.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
      <label>Date<input type="date" value={date} onChange={event => onDateChange(event.target.value)}/></label>
    </div>}
    {error && <div className="alert error" role="alert">{error}</div>}
    <div className="timeline" role="img" aria-label={`Appointment intervals for ${provider?.name || 'provider'} on ${date}`}>
      <div className="timeline-track">
        {ticks.map(hour => <span key={hour} className="timeline-tick" style={{ left: `${percent(hour * 60)}%` }} />)}
        {items.map((item, index) => <span key={`${item.kind}-${item.startTime}-${index}`} className={`timeline-interval ${item.kind}`} style={{ left: `${item.left}%`, width: `${item.width}%` }} title={item.label} aria-label={item.label} />)}
      </div>
      <div className="timeline-labels">{ticks.map(hour => <span key={hour}>{String(hour).padStart(2, '0')}:00</span>)}</div>
    </div>
    <p className="timeline-note">The day runs 08:00–20:00. Open windows are white with a teal outline; booked intervals include their sanitization buffer.</p>
    {!items.length && <p className="timeline-empty">No booked intervals for this provider and date. Matching available slots appear after a search.</p>}
  </section>;
}
