export function appointmentDateTime(appointment) {
  return `${appointment?.date || ''}T${appointment?.startTime || '00:00'}`;
}

export function calendarEscape(value = '') {
  return String(value)
    .replace(/\\/g, '\\\\')
    .replace(/\n/g, '\\n')
    .replace(/,/g, '\\,')
    .replace(/;/g, '\\;');
}

export function downloadCalendarInvite(appointment) {
  const start = appointmentDateTime(appointment);
  const end = `${appointment?.date || ''}T${appointment?.endTime || appointment?.startTime || '00:00'}`;
  const formatLocal = value => {
    const formatted = value.replace(/[-:]/g, '');
    return formatted.length === 13 ? `${formatted}00` : formatted.slice(0, 15);
  };
  const uid = `${appointment?.id || Date.now()}@careslot`;
  const summary = `CareSlot appointment with ${appointment?.providerName || 'your provider'}`;
  const description = [
    `Patient: ${appointment?.patientName || 'Patient'}`,
    `Service: ${appointment?.service || 'Appointment'}`,
    `Booking ID: ${appointment?.id || 'N/A'}`
  ].join('\n');
  const lines = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'PRODID:-//CareSlot//Appointment//EN',
    'CALSCALE:GREGORIAN',
    'BEGIN:VEVENT',
    `UID:${calendarEscape(uid)}`,
    `DTSTAMP:${new Date().toISOString().replace(/[-:]/g, '').replace(/\.\d{3}/, '')}`,
    `DTSTART:${formatLocal(start)}`,
    `DTEND:${formatLocal(end)}`,
    `SUMMARY:${calendarEscape(summary)}`,
    `DESCRIPTION:${calendarEscape(description)}`,
    'END:VEVENT',
    'END:VCALENDAR'
  ];
  const blob = new Blob([lines.join('\r\n')], { type: 'text/calendar;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = `careslot-appointment-${appointment?.id || 'invite'}.ics`;
  document.body.appendChild(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function escapeHtml(value = '') {
  return String(value).replace(/[&<>"']/g, character => ({
    '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
  }[character]));
}

export function printAppointmentPass(appointment) {
  const printWindow = window.open('', '_blank');
  if (!printWindow) throw new Error('Allow pop-ups to print your appointment pass.');
  printWindow.opener = null;
  const details = [
    ['Patient', appointment?.patientName],
    ['Provider', appointment?.providerName],
    ['Service', appointment?.service],
    ['Date', appointment?.date],
    ['Time', `${appointment?.startTime || ''} – ${appointment?.endTime || ''}`],
    ['Booking ID', appointment?.id]
  ];
  printWindow.document.write(`<!doctype html><html><head><title>CareSlot appointment pass</title>
    <style>body{font:16px Arial,sans-serif;color:#17362f;margin:40px}.pass{max-width:620px;margin:auto;border:1px solid #dce5df;border-radius:16px;padding:32px}
    h1{font-size:24px;margin:0 0 8px}.brand{color:#244f41;font-weight:bold}.hint{color:#64776e;font-size:13px;margin:0 0 24px}
    .details{display:grid;grid-template-columns:1fr 1fr;gap:14px}.item{border-top:1px solid #e6ece7;padding-top:10px}
    .label{display:block;color:#71847b;text-transform:uppercase;font-size:10px;letter-spacing:1px;margin-bottom:5px}.value{overflow-wrap:anywhere}
    @media print{body{margin:0}.pass{border:0}}</style></head><body><main class="pass"><div class="brand">+ CareSlot</div>
    <h1>Appointment pass</h1><p class="hint">Please bring this pass to your appointment.</p><section class="details">
    ${details.map(([label, value]) => `<div class="item"><span class="label">${escapeHtml(label)}</span><span class="value">${escapeHtml(value || '—')}</span></div>`).join('')}
    </section></main><script>window.onload=()=>window.print();window.onafterprint=()=>window.close();</script></body></html>`);
  printWindow.document.close();
}
