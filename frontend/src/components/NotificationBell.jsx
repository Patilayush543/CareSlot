import React, { useEffect, useState } from 'react';
import { authHeaders, listFromResponse, requestJson } from '../utils/api';

export default function NotificationBell({ api, token }) {
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);
  const unread = items.filter(item => item.read === false || item.unread === true).length;

  useEffect(() => {
    let active = true;
    async function refresh() {
      try {
        const data = await requestJson(`${api}/notifications`, { headers: authHeaders(token) });
        if (active) setItems(listFromResponse(data, ['notifications', 'items', 'data']));
      } catch (issue) {
        if (active && open) setError(issue.message || 'Could not load notifications.');
      } finally {
        if (active && open) setLoading(false);
      }
    }
    if (open) { setLoading(true); setError(''); }
    refresh();
    const timer = window.setInterval(refresh, 20000);
    return () => { active = false; window.clearInterval(timer); };
  }, [api, token, open]);

  async function markRead(id) {
    try {
      await requestJson(`${api}/notifications/read`, {
        method: 'PATCH', headers: { 'Content-Type': 'application/json', ...authHeaders(token) },
        body: JSON.stringify({ id })
      });
      setItems(current => current.map(item => item.id === id ? { ...item, read: true } : item));
    } catch (issue) {
      setError(issue.message || 'Could not mark notification as read.');
    }
  }

  return <div className="notification-wrap">
    <button type="button" className="notification-button" aria-label={`Notifications${unread ? `, ${unread} unread` : ''}`} aria-expanded={open} onClick={() => setOpen(value => !value)}>
      <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M18 9a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" /></svg>
      {unread > 0 && <i>{unread > 9 ? '9+' : unread}</i>}
    </button>
    {open && <div className="notification-popover">
      <div className="notification-title"><b>Notifications</b><span>{items.length}</span></div>
      {loading && <p className="feature-muted">Loading notifications…</p>}
      {error && <div className="alert error" role="alert">{error}</div>}
      {!loading && !error && (items.length ? items.map((item, index) => <article className="notification-item" key={item.id || index}>
        <b>{item.title || item.type || 'Update'}</b><p>{item.message || item.body || item.text || 'You have an appointment update.'}</p>
        {item.createdAt && <small>{new Date(item.createdAt).toLocaleString()}</small>}
        {item.read === false && <button type="button" className="text-action" onClick={() => markRead(item.id)}>Mark read</button>}
      </article>) : <p className="feature-muted">You’re all caught up.</p>)}
    </div>}
  </div>;
}
