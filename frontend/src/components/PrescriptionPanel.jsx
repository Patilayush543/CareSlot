import React, { useEffect, useState } from 'react';
import { authHeaders, listFromResponse, requestJson } from '../utils/api';

export default function PrescriptionPanel({ api, token, onFollowUp }) {
  const [prescriptions, setPrescriptions] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let active = true;
    requestJson(`${api}/prescriptions`, { headers: authHeaders(token) })
      .then(data => { if (active) setPrescriptions(listFromResponse(data, ['prescriptions', 'items', 'data'])); })
      .catch(issue => { if (active) setError(issue.message || 'Could not load prescriptions.'); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [api, token]);

  return <section className="feature-card prescription-card">
    <div className="feature-heading"><div><p className="eyebrow">YOUR CARE NOTES</p><h3>Prescriptions and follow-up</h3></div></div>
    {loading && <p className="feature-muted">Loading visit summaries…</p>}
    {error && <div className="alert error" role="alert">{error}</div>}
    {!loading && !error && !prescriptions.length && <p className="feature-muted">No prescriptions are available yet.</p>}
    {!loading && !error && prescriptions.map(item => <article className="prescription-entry" key={item.id}>
      <div><b>{item.providerName}</b><span>{item.diagnosis}</span>{item.medicines && <small>Medicines: {item.medicines}</small>}</div>
      {Number(item.followUpDays) > 0 && <button className="book-button" type="button" onClick={() => onFollowUp(item)}>Book recommended follow-up · {item.followUpDays}d</button>}
    </article>)}
  </section>;
}
