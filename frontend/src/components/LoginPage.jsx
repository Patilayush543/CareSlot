import React from 'react';

export default function LoginPage({
  mode, setMode, setLoginError, username, setUsername, password, setPassword,
  onSubmit, name, setName, registerUsername, setRegisterUsername, registerPassword,
  setRegisterPassword, registerConfirm, setRegisterConfirm, onRegister, error
}) {
  const isRegister = mode === 'register';
  const isStaff = mode === 'staff';
  return <main className="login-shell">
    <header className="topbar login-topbar"><a className="brand" href="#login"><span className="brand-mark">+</span> CareSlot</a><span className="brand-credit">Designed by Ayush</span></header>
    <section className="login-layout">
      <div className="login-welcome"><p className="eyebrow">YOUR TIME, WELL SPENT</p><h1>Care that fits<br />your <em>day.</em></h1><p>Find a suitable appointment, keep your plans in view, and arrive prepared.</p><div className="login-benefits"><span>✦</span><div><b>One clear place for your schedule</b><small>Book and manage appointments from your patient account.</small></div></div></div>
      <div className={`login-card ${isStaff ? 'staff-login-card' : ''}`}><div className="login-icon">{isStaff ? '▣' : '↗'}</div><p className="eyebrow">{isStaff ? 'PRIVATE STAFF ACCESS' : 'WELCOME TO CARESLOT'}</p><h2>{isStaff ? 'Staff / admin sign in' : isRegister ? 'Create your patient account' : 'Sign in to your account'}</h2><p className="login-subtitle">{isStaff ? 'Use the private staff demo account to view the full schedule.' : isRegister ? 'Create a patient account to book and manage your appointments.' : 'Continue to your appointments and available times.'}</p>
        {!isStaff && <div className="patient-switch" role="tablist" aria-label="Patient account options"><button type="button" className={!isRegister ? 'active' : ''} onClick={() => { setMode('patient'); setLoginError(''); }}>Sign In</button><button type="button" className={isRegister ? 'active' : ''} onClick={() => { setMode('register'); setLoginError(''); }}>Create Account</button></div>}
        {isRegister ? <form onSubmit={onRegister} className="login-form"><label>Full name<input autoComplete="name" value={name} onChange={e => setName(e.target.value)} required /></label><label>Username<input autoComplete="username" value={registerUsername} onChange={e => setRegisterUsername(e.target.value)} required /></label><label>Password<input type="password" autoComplete="new-password" value={registerPassword} onChange={e => setRegisterPassword(e.target.value)} required /></label><label>Confirm password<input type="password" autoComplete="new-password" value={registerConfirm} onChange={e => setRegisterConfirm(e.target.value)} required /></label>{error && <div className="alert error">{error}</div>}<button className="primary-button">Create patient account <span>→</span></button></form> : <form onSubmit={onSubmit} className="login-form"><label>Username<input autoComplete="username" value={username} onChange={e => setUsername(e.target.value)} required /></label><label>Password<input type="password" autoComplete="current-password" value={password} onChange={e => setPassword(e.target.value)} required /></label>{error && <div className="alert error">{error}</div>}<button className="primary-button">{isStaff ? 'Open staff schedule' : 'Sign in'} <span>→</span></button></form>}
        {isStaff ? <><p className="staff-note">Staff access is private and demo-only. Patient registration cannot create staff accounts.</p><button className="text-button" type="button" onClick={() => { setMode('patient'); setLoginError(''); }}>← Back to patient sign in</button></> : <button className="staff-entry" type="button" onClick={() => { setMode('staff'); setLoginError(''); }}>Staff / Admin access <span>→</span></button>}
      </div>
    </section><footer className="login-footer"><span>CareSlot <i>·</i> Designed by Ayush</span><span>Fictional sample data for demonstration</span></footer>
  </main>;
}
