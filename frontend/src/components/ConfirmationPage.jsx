import React from 'react';
import AppointmentActions from './AppointmentActions';

export default function ConfirmationPage({ appointment, onReturn, onLogout }) {
  return <main className="page-shell confirmation-shell">
    <header className="topbar"><a className="brand" href="#top"><span className="brand-mark">+</span> CareSlot</a><button className="logout-button" onClick={onLogout}>Log out</button></header>
    <section className="confirmation-card">
      <div className="confirmation-icon">✓</div>
      <p className="eyebrow">APPOINTMENT CONFIRMED</p>
      <h1>Thank you, your appointment is booked</h1>
      <p className="confirmation-intro">Your appointment has been added to your schedule.</p>
      <div className="confirmation-details">
        <div><span>Patient</span><b>{appointment.patientName}</b></div>
        <div><span>Doctor</span><b>{appointment.providerName}</b></div>
        <div><span>Service</span><b>{appointment.service}</b></div>
        <div><span>Date</span><b>{appointment.date}</b></div>
        <div><span>Time</span><b>{appointment.startTime} – {appointment.endTime}</b></div>
        <div><span>Booking ID</span><b className="booking-id">{appointment.id}</b></div>
      </div>
      <AppointmentActions appointment={appointment} />
      <button className="primary-button confirmation-button" onClick={onReturn}>Return to my appointments <span>→</span></button>
    </section>
  </main>;
}
