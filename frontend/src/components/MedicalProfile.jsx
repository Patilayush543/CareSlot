import React, { useEffect, useState } from 'react';
import { authHeaders, requestJson } from '../utils/api';

export default function MedicalProfile({ api, token, appointmentId }) {
  const [profile, setProfile] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    requestJson(`${api}/patients/profile?appointmentId=${encodeURIComponent(appointmentId)}`, {
      headers: authHeaders(token)
    }).then(data => { if (active) setProfile(data); })
      .catch(issue => { if (active) setError(issue.message || 'Medical profile is unavailable.'); });
    return () => { active = false; };
  }, [api, token, appointmentId]);

  if (error) return <p className="medical-profile-error" role="status">{error}</p>;
  if (!profile) return <p className="medical-profile-loading">Loading medical card…</p>;
  return <div className="patient-medical-card">
    <b>Patient medical card</b>
    <span>Age {profile.age || '—'} · Blood group {profile.bloodGroup || '—'}</span>
    <span>Allergies: {profile.allergies || 'Not recorded'}</span>
    <span>Emergency contact: {profile.emergencyContact || 'Not recorded'}</span>
  </div>;
}
