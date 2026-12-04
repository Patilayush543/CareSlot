import React, { useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './style.css';
import AdminMetricsDashboard from './components/AdminMetricsDashboard';
import AppointmentList from './components/AppointmentList';
import ConfirmationPage from './components/ConfirmationPage';
import IntervalTreeInspector from './components/IntervalTreeInspector';
import LoginPage from './components/LoginPage';
import NotificationBell from './components/NotificationBell';
import ProviderTimeline from './components/ProviderTimeline';
import PrescriptionPanel from './components/PrescriptionPanel';
import SlotSuggestions from './components/SlotSuggestions';
import WaitlistPanel from './components/WaitlistPanel';
import { authHeaders, listFromResponse, requestJson } from './utils/api';

const API = (import.meta.env.VITE_API_URL || 'http://localhost:8080/api').replace(/\/$/, '');
const tomorrowDate = new Date();
tomorrowDate.setDate(tomorrowDate.getDate() + 1);
const tomorrow = `${tomorrowDate.getFullYear()}-${String(tomorrowDate.getMonth() + 1).padStart(2, '0')}-${String(tomorrowDate.getDate()).padStart(2, '0')}`;

function App() {
  const [providers, setProviders] = useState([]);
  const [session, setSession] = useState(null);
  const [loginUsername, setLoginUsername] = useState('');
  const [loginPassword, setLoginPassword] = useState('');
  const [loginError, setLoginError] = useState('');
  const [authMode, setAuthMode] = useState('patient');
  const [registerName, setRegisterName] = useState('');
  const [registerUsername, setRegisterUsername] = useState('');
  const [registerPassword, setRegisterPassword] = useState('');
  const [registerConfirm, setRegisterConfirm] = useState('');
  const [providerId, setProviderId] = useState('');
  const [date, setDate] = useState(tomorrow);
  const [duration, setDuration] = useState(30);
  const [serviceType, setServiceType] = useState('Specialist Review');
  const [timeOfDay, setTimeOfDay] = useState('any');
  const [from, setFrom] = useState('09:00');
  const [to, setTo] = useState('17:00');
  const [slots, setSlots] = useState([]);
  const [slotsScope, setSlotsScope] = useState(null);
  const [appointments, setAppointments] = useState([]);
  const [confirmedAppointment, setConfirmedAppointment] = useState(null);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  async function refreshAppointments(token) {
    try {
      const data = await requestJson(`${API}/appointments`, { headers: authHeaders(token) });
      setAppointments(listFromResponse(data, ['appointments', 'items', 'data']));
    } catch (issue) {
      setError(issue.message || 'Could not load appointments. Please log in again.');
    }
  }

  useEffect(() => {
    requestJson(`${API}/providers`).then(data => {
      const list = listFromResponse(data, ['providers', 'items', 'data']);
      setProviders(list);
      if (list.length) setProviderId(String(list[0].id));
    }).catch(() => setError('Could not connect to the Java server. Start the backend and refresh this page.'));
  }, []);

  useEffect(() => { if (session) refreshAppointments(session.token); }, [session]);

  async function submitLogin(event) {
    event.preventDefault();
    setLoginError('');
    try {
      const data = await requestJson(`${API}/login`, {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ username: loginUsername, password: loginPassword })
      });
      setSession(data);
      setError('');
    } catch (issue) { setLoginError(connectionMessage(issue, 'Login failed.')); }
  }

  async function submitRegister(event) {
    event.preventDefault();
    setLoginError('');
    if (registerPassword !== registerConfirm) {
      setLoginError('Passwords do not match.');
      return;
    }
    try {
      const data = await requestJson(`${API}/register`, {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ displayName: registerName, username: registerUsername, password: registerPassword })
      });
      setSession(data);
      setError('');
    } catch (issue) { setLoginError(connectionMessage(issue, 'Registration failed.')); }
  }

  async function logout() {
    if (session) await fetch(`${API}/logout`, { method: 'POST', headers: authHeaders(session.token) }).catch(() => {});
    setSession(null);
    setAppointments([]);
    setSlots([]);
    setSlotsScope(null);
    setConfirmedAppointment(null);
    setMessage('');
    setError('');
  }

  function changeProvider(value) {
    setProviderId(value);
    setSlots([]);
    setSlotsScope(null);
  }

  function changeDate(value) {
    setDate(value);
    setSlots([]);
    setSlotsScope(null);
  }

  function changeDuration(value) {
    setDuration(value);
    setSlots([]);
    setSlotsScope(null);
  }

  function changeService(value) {
    setServiceType(value);
    const durations = {
      'General Consultation': 15,
      'Specialist Review': 30,
      'Dental/Minor Procedure': 45,
      'Full Diagnostics': 60
    };
    changeDuration(durations[value]);
  }

  function changeTimeRange(setter, value) {
    setter(value);
    setSlots([]);
    setSlotsScope(null);
  }

  async function search(event) {
    event.preventDefault();
    setError('');
    setMessage('');
    setLoading(true);
    setSlots([]);
    setSlotsScope(null);
    const periods = {
      any: [toMinutes(from), toMinutes(to)],
      morning: [8 * 60, 12 * 60],
      afternoon: [12 * 60, 17 * 60],
      evening: [17 * 60, 20 * 60]
    };
    const [rangeFrom, rangeTo] = periods[timeOfDay];
    const params = new URLSearchParams({ providerId, date, duration, from: rangeFrom, to: rangeTo });
    try {
      const data = await requestJson(`${API}/slots?${params}`, { headers: authHeaders(session.token) });
      const results = listFromResponse(data, ['slots', 'items', 'data']);
      setSlots(results);
      setSlotsScope({ providerId: String(providerId), date });
      if (!results.length) setMessage('No matching times. Try a wider time range or another date.');
    } catch (issue) { setError(issue.message || 'Search failed.'); }
    finally { setLoading(false); }
  }

  async function book(slot, bookingDate = date) {
    setError('');
    setMessage('');
    try {
      const data = await requestJson(`${API}/appointments`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', ...authHeaders(session.token) },
        body: JSON.stringify({ providerId, date: bookingDate, startTime: slot.startTime, endTime: slot.endTime, serviceType })
      });
      setAppointments(current => [...current, data].sort((a, b) => a.date.localeCompare(b.date) || a.startTime.localeCompare(b.startTime)));
      setSlots(current => current.filter(item => item.startTime !== slot.startTime));
      setConfirmedAppointment(data);
    } catch (issue) { setError(issue.message || 'Booking failed.'); }
  }

  async function cancelAppointment(appointment) {
    if (!window.confirm(`Cancel the appointment with ${appointment.providerName} at ${appointment.startTime}?`)) return;
    setError('');
    setMessage('');
    try {
      const data = await requestJson(`${API}/appointments/${encodeURIComponent(appointment.id)}`, {
        method: 'DELETE', headers: authHeaders(session.token)
      });
      setAppointments(current => current.filter(item => item.id !== appointment.id));
      setMessage(`Cancelled ${data.startTime || appointment.startTime}–${data.endTime || appointment.endTime} with ${data.providerName || appointment.providerName}.`);
    } catch (issue) { setError(issue.message || 'Cancellation failed.'); }
  }

  function onRescheduled(updated) {
    setAppointments(current => current.map(item => item.id === updated.id ? updated : item)
      .sort((a, b) => a.date.localeCompare(b.date) || a.startTime.localeCompare(b.startTime)));
    setMessage(`Rescheduled with ${updated.providerName} to ${updated.date} at ${updated.startTime}.`);
  }

  function chooseFollowUp(prescription) {
    const followUpDate = new Date(Number(prescription.createdAt) + Number(prescription.followUpDays) * 24 * 60 * 60 * 1000);
    const formatted = `${followUpDate.getFullYear()}-${String(followUpDate.getMonth() + 1).padStart(2, '0')}-${String(followUpDate.getDate()).padStart(2, '0')}`;
    setProviderId(prescription.providerId || providerId);
    setDate(formatted);
    setSlots([]);
    setSlotsScope(null);
    setMessage(`Follow-up search prepared for ${formatted}. Choose “Find available times” to continue.`);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  if (!session) return <LoginPage
    mode={authMode} setMode={setAuthMode} setLoginError={setLoginError}
    username={loginUsername} setUsername={setLoginUsername} password={loginPassword} setPassword={setLoginPassword}
    onSubmit={submitLogin} name={registerName} setName={setRegisterName} registerUsername={registerUsername}
    setRegisterUsername={setRegisterUsername} registerPassword={registerPassword} setRegisterPassword={setRegisterPassword}
    registerConfirm={registerConfirm} setRegisterConfirm={setRegisterConfirm} onRegister={submitRegister} error={loginError}
  />;
  if (confirmedAppointment) return <ConfirmationPage appointment={confirmedAppointment} onReturn={() => setConfirmedAppointment(null)} onLogout={logout} />;

  const isAdmin = session.role === 'ADMIN';
  const isDoctor = session.role === 'DOCTOR';
  const isStaff = isAdmin || isDoctor;
  const provider = providers.find(item => String(item.id) === String(providerId));
  const visibleSlots = slotsScope?.providerId === String(providerId) && slotsScope?.date === date ? slots : [];
  return <main className="page-shell">
    <header className="topbar"><a className="brand" href="#top"><span className="brand-mark">+</span> CareSlot</a><div className="user-tools"><NotificationBell api={API} token={session.token}/><span className="user-greeting">{session.displayName}<small>{isAdmin ? 'ADMIN' : isDoctor ? 'DOCTOR' : 'PATIENT'}</small></span><button className="logout-button" onClick={logout}>Log out</button></div></header>
    <section className="hero" id="top">
      <div className="hero-copy"><p className="eyebrow">A LITTLE EASIER TO GET CARE</p><h1>Find a time<br /><em>that works.</em></h1><p className="intro">Choose a provider and a time window. We’ll find the earliest appointments that fit.</p><div className="hero-note"><span>✳</span><span>Simple scheduling, with no overlapping bookings.</span></div></div>
      <div className="hero-art" aria-hidden="true"><div className="sun" /><div className="art-card"><div className="art-card-top"><span>YOUR DAY</span><span>✦</span></div><div className="art-time">10:30</div><div className="art-line" /><div className="art-doctor"><div className="avatar">AR</div><div><b>Dr. Anaya Rao</b><small>General Physician</small></div><span className="art-check">✓</span></div></div><div className="floating-pill">A good time for you <span>↗</span></div><div className="sparkle">✳</div></div>
    </section>
    <section className="booking-layout">
      {isStaff ? <div className="search-card admin-summary"><p className="eyebrow">{isDoctor ? 'DOCTOR WORKSPACE' : 'ADMIN WORKSPACE'}</p><h2>{isDoctor ? 'Your provider schedule' : 'Clinic schedule'}</h2><p>{isDoctor ? 'Appointments assigned to your provider appear here with the patient and service details.' : 'All confirmed appointments appear on this page with the patient and provider assigned to each slot.'}</p><div className="admin-stat"><b>{appointments.length}</b><span>{isDoctor ? 'appointments assigned to you' : 'appointments in the schedule'}</span></div><div className="admin-tip">{isDoctor ? 'You can view and cancel appointments assigned to your provider.' : 'Patient accounts can search and reserve open appointment times. The admin account can view the complete schedule.'}</div></div> : <form className="search-card" onSubmit={search}>
        <div className="section-heading"><div><p className="eyebrow">YOUR APPOINTMENT</p><h2>Let’s find your slot</h2></div><span className="step">01 <i>/ 02</i></span></div>
        <div className="signed-in-note">Booking as <b>{session.displayName}</b></div>
        <label>Choose a service provider<select value={providerId} onChange={event => changeProvider(event.target.value)} required>{providers.map(item => <option key={item.id} value={item.id}>{item.name} · {item.service}</option>)}</select></label>
        <div className="field-row"><label>Date<input type="date" min={tomorrow} value={date} onChange={event => changeDate(event.target.value)} required /></label><label>Service type<select value={serviceType} onChange={event => changeService(event.target.value)}><option>General Consultation</option><option>Specialist Review</option><option>Dental/Minor Procedure</option><option>Full Diagnostics</option></select></label></div>
        <div className="field-row"><label>Time of day<select value={timeOfDay} onChange={event => setTimeOfDay(event.target.value)}><option value="any">Any time</option><option value="morning">Morning · before noon</option><option value="afternoon">Afternoon · 12–17</option><option value="evening">Evening · 17–20</option></select></label><label>Duration<input value={`${duration} minutes`} readOnly aria-label="Service duration" /></label></div>
        <div className="field-row"><label>From<input type="time" value={from} onChange={event => changeTimeRange(setFrom, event.target.value)} required /></label><label>Until<input type="time" value={to} onChange={event => changeTimeRange(setTo, event.target.value)} required /></label></div>
        <button className="primary-button" disabled={!providerId || loading}>{loading ? 'Finding times…' : 'Find available times'} <span>→</span></button>
        <p className="privacy-note"><span>✦</span> This demo uses fictional providers and sample bookings.</p>
      </form>}
      <div className="results-area">
        <div className="results-heading"><div><p className="eyebrow">{isAdmin ? 'ADMIN SCHEDULE' : isDoctor ? 'YOUR PROVIDER SCHEDULE' : 'AVAILABLE TIMES'}</p><h2>{isAdmin ? 'All appointments' : isDoctor ? 'Your appointments' : visibleSlots.length ? `${visibleSlots.length} good options` : 'Your matches will appear here'}</h2></div><span className="result-icon">◷</span></div>
        {error && <div className="alert error" role="alert">{error}</div>}
        {message && <div className="alert success" role="status">✓ &nbsp;{message}</div>}
        {!isStaff && (visibleSlots.length ? <div className="slot-list">{visibleSlots.map((slot, index) => <article className="slot-card" key={`${slot.startTime}-${slot.endTime}`}><div className="slot-date"><span>{new Date(`${date}T12:00:00`).toLocaleDateString(undefined, { weekday: 'short' }).toUpperCase()}</span><b>{slot.startTime}</b><small>to {slot.endTime}</small></div><div className="slot-info"><b>{provider?.name}</b><span>{provider?.service}</span><small>{new Date(`${date}T12:00:00`).toLocaleDateString(undefined, { month: 'long', day: 'numeric' })}</small></div><button className="book-button" onClick={() => book(slot)}>Book <span>↗</span></button>{index === 0 && <span className="best-badge">EARLIEST</span>}</article>)}</div> : <><div className="empty-state"><div className="empty-illustration"><div className="calendar-icon"><span>JUL</span><b>24</b><i>✓</i></div><span className="empty-spark">✦</span></div><h3>Good things take a moment.</h3><p>Search to see appointment times that fit your day.</p></div>{slotsScope?.providerId === String(providerId) && slotsScope?.date === date && <SlotSuggestions api={API} token={session.token} providerId={providerId} date={date} duration={duration} from={toMinutes(from)} to={toMinutes(to)} onBook={book}/>}</>)}
        {!isStaff && <div className="results-foot"><span className="mini-dot" /> Times are ranked from earliest to latest</div>}
        <AppointmentList appointments={appointments} providers={providers} isAdmin={isAdmin} isDoctor={isDoctor} onCancel={cancelAppointment} onRescheduled={onRescheduled} onStatusUpdated={() => refreshAppointments(session.token)} api={API} token={session.token}/>
      </div>
    </section>
    {isAdmin && <AdminMetricsDashboard api={API} token={session.token} providers={providers}/>}
    <ProviderTimeline api={API} token={session.token} displayName={session.displayName} appointments={appointments} slots={visibleSlots} providerId={providerId} date={date} providers={providers} isStaff={isStaff} onProviderChange={changeProvider} onDateChange={changeDate}/>
    {!isStaff && <WaitlistPanel api={API} token={session.token} providers={providers} date={date} duration={duration} serviceType={serviceType}/>}
    {!isStaff && <PrescriptionPanel api={API} token={session.token} onFollowUp={chooseFollowUp}/>}
    {isAdmin && <IntervalTreeInspector api={API} token={session.token} providerId={providerId} date={date}/>}
    <footer><span>CareSlot <i>·</i> Designed by Ayush</span><span>Fictional sample data for demonstration</span></footer>
  </main>;
}

function toMinutes(time) { const [hour, minute] = time.split(':').map(Number); return hour * 60 + minute; }

function connectionMessage(issue, fallback) {
  if (issue instanceof TypeError) return 'Cannot reach the Java server. Run “CareSlot: Start project” in VS Code, then try again.';
  return issue.message || fallback;
}

createRoot(document.getElementById('root')).render(<React.StrictMode><App /></React.StrictMode>);
