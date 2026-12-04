import React, { useEffect, useState } from 'react';
import { authHeaders, requestJson } from '../utils/api';

function summarize(data) {
  if (Array.isArray(data)) return { entries: data, title: 'Interval tree entries' };
  if (data && typeof data === 'object') {
    if ('low' in data && 'high' in data && 'maxEnd' in data) return { root: data, title: 'Interval tree root' };
    const entries = data.intervals || data.nodes || data.entries || data.tree;
    if (Array.isArray(entries)) return { entries, title: data.message || 'Interval tree entries' };
    return { entries: [data], title: data.message || 'Interval tree snapshot' };
  }
  return { entries: [], title: 'Interval tree snapshot' };
}

function clock(value) {
  const hour = Math.floor(Number(value) / 60);
  const minute = Number(value) % 60;
  return `${String(hour).padStart(2, '0')}:${String(minute).padStart(2, '0')}`;
}

function TreeNode({ node }) {
  if (!node) return <span className="tree-null">∅</span>;
  return <details className="tree-node" open>
    <summary><b>{node.type || 'INTERVAL'}</b><span>{clock(node.low)}–{clock(node.high)}</span><small>maxEnd {clock(node.maxEnd)}</small>
      {node.patientName && <small>{node.patientName}</small>}</summary>
    {(node.left || node.right) && <div className="tree-children">
      <div><small>left</small><TreeNode node={node.left}/></div>
      <div><small>right</small><TreeNode node={node.right}/></div>
    </div>}
  </details>;
}

export default function IntervalTreeInspector({ api, token, providerId, date }) {
  const [open, setOpen] = useState(false);
  const [data, setData] = useState(null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!open || !providerId || !date) return undefined;
    const controller = new AbortController();
    const params = new URLSearchParams({ providerId, date });
    setLoading(true);
    setError('');
    requestJson(`${api}/debug/interval-tree?${params}`, {
      headers: authHeaders(token),
      signal: controller.signal
    }).then(setData).catch(issue => {
      if (issue.name !== 'AbortError') setError(issue.message || 'Could not load interval tree.');
    }).finally(() => setLoading(false));
    return () => controller.abort();
  }, [api, token, providerId, date, open]);

  const result = data === null ? null : summarize(data);
  return <section className="feature-card inspector-card">
    <button type="button" className="inspector-toggle" aria-expanded={open} onClick={() => setOpen(value => !value)}>
      <span><span className="eyebrow">DEVELOPER VIEW</span><b>Live Interval Tree Inspector</b></span><span aria-hidden="true">↗</span>
    </button>
    {open && <div className="tree-drawer-backdrop" onClick={() => setOpen(false)}>
      <section className="tree-drawer" role="dialog" aria-modal="true" aria-label="Live Interval Tree Inspector" onClick={event => event.stopPropagation()}>
        <button type="button" className="tree-drawer-close" onClick={() => setOpen(false)} aria-label="Close interval tree inspector">×</button>
        <div className="inspector-content">
      {loading && <p className="feature-muted">Loading the interval-tree snapshot…</p>}
      {error && <div className="alert error" role="alert">{error}</div>}
      {!loading && result && <><p className="feature-muted">{result.title} · Provider {providerId} · {date}</p>
        {result.root && <div className="tree-visualizer"><TreeNode node={result.root}/></div>}
        <div className="tree-entries">{(result.entries || []).map((entry, index) =>
          entry && 'low' in entry ? <div className="tree-visualizer" key={index}><TreeNode node={entry}/></div>
            : <pre key={index}>{JSON.stringify(entry, null, 2)}</pre>)}</div>
        {!result.root && !result.entries?.length && <p className="feature-muted">No interval entries returned.</p>}
      </>}
        </div>
      </section>
    </div>}
  </section>;
}
