import React, { useEffect, useState } from 'react';
import { authHeaders, listFromResponse, requestJson } from '../utils/api';

export default function SlotSuggestions({ api, token, providerId, date, duration, from, to, onBook }) {
  const [suggestions, setSuggestions] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    const params = new URLSearchParams({ providerId, date, duration, from, to });
    requestJson(`${api}/slots/suggest?${params}`, { headers: authHeaders(token) })
      .then(data => { if (active) setSuggestions(listFromResponse(data, ['suggestions', 'slots', 'items', 'data'])); })
      .catch(issue => { if (active) setError(issue.message || 'Could not load alternative times.'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [api, token, providerId, date, duration, from, to]);

  return <section className="suggestion-panel">
    <div className="booked-heading"><div><p className="eyebrow">ALTERNATIVES</p><h3>Suggested times</h3></div></div>
    {loading && <p className="feature-muted">Looking for nearby options…</p>}
    {error && <div className="alert error" role="alert">{error}</div>}
    {!loading && !error && (suggestions.length ? <div className="suggestion-list">{suggestions.map((slot, index) =>
      <article className="suggestion-row" key={`${slot.date || date}-${slot.startTime || index}`}>
        <span><b>{slot.startTime || slot.start || 'Time to confirm'}</b><small>{slot.date || date}{slot.endTime ? ` · until ${slot.endTime}` : ''}</small></span>
        {slot.startTime && slot.endTime && <button className="book-button" type="button" onClick={() => onBook(slot, slot.date || date)}>Book</button>}
      </article>)}</div> : <p className="feature-muted">No alternative times were found.</p>)}
  </section>;
}
