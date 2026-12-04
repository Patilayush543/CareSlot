import React, { useMemo, useState } from 'react';
import AppointmentActions from './AppointmentActions';
import MedicalProfile from './MedicalProfile';
import ClinicalActions from './ClinicalActions';

export default function AppointmentList({ appointments, providers, isAdmin, isDoctor, onCancel, onRescheduled, onStatusUpdated, api, token }) {
  const [query, setQuery] = useState('');
  const [provider, setProvider] = useState('');
  const [dateFrom, setDateFrom] = useState('');
  const [dateTo, setDateTo] = useState('');
  const [status, setStatus] = useState('all');
  const filtered = useMemo(() => appointments.filter(item => {
    const text = `${item.patientName || ''} ${item.providerName || ''} ${item.service || ''} ${item.id || ''}`.toLowerCase();
    return (!query || text.includes(query.toLowerCase())) &&
      (!provider || String(item.providerId ?? item.provider?.id ?? '') === provider || item.providerName === providers.find(p => String(p.id) === provider)?.name) &&
      (!dateFrom || item.date >= dateFrom) && (!dateTo || item.date <= dateTo) &&
      (status === 'all' || String(item.status || 'BOOKED').toUpperCase() === status);
  }), [appointments, query, provider, dateFrom, dateTo, status, providers]);
  const heading = isAdmin ? 'Who’s booked' : isDoctor ? 'Your appointments' : 'Your appointments';

  return <section className="booked-panel">
    <div className="booked-heading"><div><p className="eyebrow">{isAdmin ? 'FULL REGISTER' : isDoctor ? 'YOUR PROVIDER SCHEDULE' : 'YOUR SCHEDULE'}</p><h3>{heading}</h3></div><span className="booking-count">{filtered.length}</span></div>
    <div className="appointment-filters" aria-label="Filter appointments">
      <label className="filter-search">Search<input type="search" value={query} onChange={event => setQuery(event.target.value)} placeholder="Name, service or booking ID" /></label>
      <label>Provider<select value={provider} onChange={event => setProvider(event.target.value)}><option value="">All providers</option>{providers.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
      <label>From<input type="date" value={dateFrom} onChange={event => setDateFrom(event.target.value)} /></label>
      <label>To<input type="date" value={dateTo} onChange={event => setDateTo(event.target.value)} /></label>
      <label>Status<select value={status} onChange={event => setStatus(event.target.value)}><option value="all">All statuses</option><option value="BOOKED">Booked</option><option value="CONFIRMED">Confirmed</option><option value="CANCELLED">Cancelled</option></select></label>
    </div>
    {filtered.length ? <div className="booked-list">{filtered.map(appointment => <article className="booked-row" key={appointment.id}>
      <div className="booked-time"><b>{appointment.startTime}</b><span>{appointment.endTime}</span></div>
      <div className="booked-person"><b>{appointment.patientName || 'Patient'}</b><span>{appointment.providerName || 'Provider'} · {appointment.date}</span></div>
      <div className="booked-actions"><AppointmentActions appointment={appointment} api={api} token={token} canReschedule={!isAdmin && !isDoctor && String(appointment.status || 'BOOKED').toUpperCase() === 'BOOKED'} onRescheduled={onRescheduled}/>
        {['BOOKED', 'CHECKED_IN'].includes(String(appointment.status || 'BOOKED').toUpperCase()) && <button className="cancel-button" onClick={() => onCancel(appointment)}>Cancel</button>}
        {(isDoctor || isAdmin) && <ClinicalActions api={api} token={token} appointment={appointment} onUpdated={onStatusUpdated}/>}
      </div>
      <span className="booking-status">{appointment.status || 'BOOKED'}</span>
      {(isDoctor || isAdmin) && <MedicalProfile api={api} token={token} appointmentId={appointment.id}/>}
    </article>)}</div> : <p className="no-bookings">{appointments.length ? 'No appointments match these filters.' : 'No appointments have been booked yet.'}</p>}
  </section>;
}
