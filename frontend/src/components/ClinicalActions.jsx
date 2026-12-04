import React, { useState } from 'react';
import { authHeaders, requestJson } from '../utils/api';

const transitions = {
  BOOKED: ['CHECKED_IN', 'NO_SHOW'],
  CHECKED_IN: ['IN_CONSULTATION', 'NO_SHOW'],
  IN_CONSULTATION: ['COMPLETED']
};

export default function ClinicalActions({ api, token, appointment, onUpdated }) {
  const [error, setError] = useState('');
  const actions = transitions[String(appointment.status || 'BOOKED').toUpperCase()] || [];

  async function update(status) {
    setError('');
    let diagnosis;
    let medicines;
    let followUpDays = 0;
    if (status === 'COMPLETED') {
      diagnosis = window.prompt('Diagnosis notes:');
      if (diagnosis === null) return;
      medicines = window.prompt('Prescribed medicines (optional):') || '';
      const followUp = window.prompt('Recommended follow-up days: enter 7, 14, 30, or 0 for none.', '0');
      if (followUp === null) return;
      followUpDays = Number(followUp);
    }
    try {
      await requestJson(`${api}/appointments/status`, {
        method: 'PATCH',
        headers: { 'Content-Type': 'application/json', ...authHeaders(token) },
        body: JSON.stringify({ appointmentId: appointment.id, status, diagnosis, medicines, followUpDays })
      });
      onUpdated();
    } catch (issue) {
      setError(issue.message || 'Could not update appointment status.');
    }
  }

  if (!actions.length) return null;
  return <div className="clinical-actions">
    {actions.map(status => <button key={status} type="button" className="text-action" onClick={() => update(status)}>
      {status.replace(/_/g, ' ')}
    </button>)}
    {error && <span className="inline-error" role="alert">{error}</span>}
  </div>;
}
