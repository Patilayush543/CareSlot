import React, { useEffect, useState } from 'react';
import { authHeaders, listFromResponse, requestJson } from '../utils/api';

export default function WaitlistPanel({ api, token, providers = [], date, duration, serviceType }) {
  const [open, setOpen] = useState(false);
  const [entries, setEntries] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const [providerId, setProviderId] = useState(providers[0]?.id || '');
  const [urgency, setUrgency] = useState('ROUTINE');
  useEffect(() => {
    if (!providerId && providers.length) setProviderId(String(providers[0].id));
  }, [providerId, providers]);

  async function join(event) {
    event.preventDefault();
    setLoading(true);
    setError('');
    try {
      const data = await requestJson(`${api}/waitlist`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', ...authHeaders(token) },
        body: JSON.stringify({ providerId, date, urgency, duration, serviceType })
      });
      setEntries(listFromResponse(data, ['waitlist', 'entries', 'items', 'data']));
      setOpen(true);
    } catch (issue) {
      setError(issue.message || 'Could not join the waitlist.');
    } finally {
      setLoading(false);
    }
  }

  async function toggle() {
    const next = !open;
    setOpen(next);
    if (!next) return;
    setLoading(true);
    setError('');
    try {
      const data = await requestJson(`${api}/waitlist`, { headers: authHeaders(token) });
      setEntries(listFromResponse(data, ['waitlist', 'entries', 'items', 'data']));
    } catch (issue) {
      setError(issue.message || 'Could not load the waitlist.');
    } finally {
      setLoading(false);
    }
  }

  return <section className="feature-card waitlist-card">
    <form className="waitlist-join" onSubmit={join}>
      <div className="feature-heading"><div><p className="eyebrow">BACKUP OPTION</p><h3>Join the urgency waitlist</h3></div></div>
      <div className="waitlist-fields">
        <label>Provider<select value={providerId} onChange={event => setProviderId(event.target.value)} required>{providers.map(provider => <option key={provider.id} value={provider.id}>{provider.name}</option>)}</select></label>
        <label>Date<input type="date" value={date} readOnly /></label>
        <label>Urgency<select value={urgency} onChange={event => setUrgency(event.target.value)}><option value="ROUTINE">Routine</option><option value="URGENT">Urgent</option><option value="EMERGENCY">Emergency</option></select></label>
        <button className="book-button" type="submit" disabled={loading || !providerId}>{loading ? 'Joining…' : 'Join waitlist'}</button>
      </div>
      <p className="feature-muted">{serviceType} · {duration} minutes · patients are promoted by urgency, then registration time.</p>
    </form>
    <button className="inspector-toggle" type="button" aria-expanded={open} onClick={toggle}>
      <span><span className="eyebrow">YOUR REQUESTS</span><b>Waitlist</b></span><span aria-hidden="true">{open ? '−' : '+'}</span>
    </button>
    {open && <div className="inspector-content">
      {loading && <p className="feature-muted">Loading waitlist…</p>}
      {error && <div className="alert error" role="alert">{error}</div>}
      {!loading && !error && (entries.length ? entries.map((entry, index) => <p className="waitlist-entry" key={entry.id || index}>
        {entry.urgency || entry.message || entry.providerName || 'Waitlist request'}{entry.date ? ` · ${entry.date}` : ''}{entry.patientName ? ` · ${entry.patientName}` : ''}
      </p>) : <p className="feature-muted">No waitlist requests found.</p>)}
    </div>}
  </section>;
}
