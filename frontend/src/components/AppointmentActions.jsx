import React, { useState } from 'react';
import { downloadCalendarInvite, printAppointmentPass } from '../utils/appointments';
import { authHeaders, requestJson } from '../utils/api';

export default function AppointmentActions({ appointment, api, token, canReschedule, onRescheduled }) {
  const [error, setError] = useState('');
  const [date, setDate] = useState(appointment.date);
  const [time, setTime] = useState(appointment.startTime);

  async function reschedule(event) {
    event.preventDefault();
    setError('');
    const [startHour, startMinute] = time.split(':').map(Number);
    const duration = timeMinutes(appointment.endTime) - timeMinutes(appointment.startTime);
    const endMinute = startHour * 60 + startMinute + duration;
    const endTime = `${String(Math.floor(endMinute / 60)).padStart(2, '0')}:${String(endMinute % 60).padStart(2, '0')}`;
    try {
      const updated = await requestJson(`${api}/appointments/reschedule`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', ...authHeaders(token) },
        body: JSON.stringify({ appointmentId: appointment.id, date, startTime: time, endTime })
      });
      onRescheduled?.(updated);
    } catch (issue) {
      setError(issue.message || 'Could not reschedule this appointment.');
    }
  }

  function printPass() {
    setError('');
    try {
      printAppointmentPass(appointment);
    } catch (issue) {
      setError(issue.message || 'Could not open the printable pass.');
    }
  }
  return <div className="appointment-actions">
    <button type="button" className="text-action" onClick={() => downloadCalendarInvite(appointment)}>Add to calendar</button>
    <button type="button" className="text-action" onClick={printPass}>Print pass</button>
    {canReschedule && <details className="reschedule-details"><summary>Reschedule</summary><form onSubmit={reschedule}>
      <label>Date<input type="date" value={date} onChange={event => setDate(event.target.value)} required /></label>
      <label>Start time<input type="time" value={time} onChange={event => setTime(event.target.value)} required /></label>
      <button type="submit" className="text-action">Check and move</button>
    </form></details>}
    {error && <span className="inline-error" role="alert">{error}</span>}
  </div>;
}

function timeMinutes(value) {
  const [hour, minute] = value.split(':').map(Number);
  return hour * 60 + minute;
}
