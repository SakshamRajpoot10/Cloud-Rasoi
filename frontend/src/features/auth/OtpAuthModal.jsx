import React, { useState, useEffect } from 'react';
import { Phone, Mail, ShieldCheck, X, ArrowLeft, KeyRound, CheckCircle2 } from 'lucide-react';
import { api } from '../../shared/api/client';

export default function OtpAuthModal({ isOpen, onClose, onSuccess }) {
  // mode: 'otp' | 'forgot' | 'staff-password'
  const [mode, setMode] = useState('otp');
  // channel: 'PHONE' (primary) | 'EMAIL' (secondary)
  const [channel, setChannel] = useState('PHONE');
  // step: 'input' | 'verify' | 'link-phone' | 'link-verify'
  const [step, setStep] = useState('input');

  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [otpCode, setOtpCode] = useState('');
  const [challenge, setChallenge] = useState(null);
  const [pendingUser, setPendingUser] = useState(null);

  // Staff fallback login
  const [staffUser, setStaffUser] = useState('');
  const [staffPass, setStaffPass] = useState('');

  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [info, setInfo] = useState('');
  const [phoneEmailEnabled, setPhoneEmailEnabled] = useState(false);

  useEffect(() => {
    if (!isOpen) return;
    api.phoneEmailStatus().then((res) => setPhoneEmailEnabled(Boolean(res?.enabled))).catch(() => setPhoneEmailEnabled(false));
    const onKey = (e) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [isOpen, onClose]);

  const handleContinueWithPhoneEmail = async () => {
    if (busy) return;
    setError('');
    setInfo('');
    setBusy(true);
    try {
      const start = await api.startPhoneEmail('LOGIN');
      if (start?.authorizationUrl) {
        window.location.assign(start.authorizationUrl);
      }
    } catch (err) {
      setError(err.message || 'Phone sign-in is temporarily unavailable. Please use another sign-in option.');
    } finally {
      setBusy(false);
    }
  };

  if (!isOpen) return null;

  const resetTo = (nextMode, nextChannel = 'PHONE') => {
    setMode(nextMode);
    setChannel(nextChannel);
    setStep('input');
    setOtpCode('');
    setChallenge(null);
    setError('');
    setInfo('');
  };

  const handleSendOtp = async (e) => {
    e.preventDefault();
    setError('');
    setInfo('');
    const isLink = step === 'link-phone';
    const activeChannel = isLink ? 'PHONE' : (mode === 'forgot' ? (email.includes('@') ? 'EMAIL' : 'PHONE') : channel);
    const target = isLink ? phone : (mode === 'forgot' ? (email || phone) : (channel === 'PHONE' ? phone : email));
    const purpose = isLink ? 'LINK_PHONE' : (mode === 'forgot' ? 'RECOVERY' : 'LOGIN');

    setBusy(true);
    try {
      const data = await api.requestOtp(activeChannel, target, purpose);
      setChallenge(data);
      setOtpCode('');
      setStep(isLink ? 'link-verify' : 'verify');
      setInfo(data.message || `OTP sent to ${data.maskedTarget}`);
    } catch (err) {
      setError(err.message || 'Could not send OTP.');
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    if (!challenge) return;
    setError('');
    setInfo('');
    setBusy(true);
    try {
      const res = await api.verifyOtp(challenge.challengeId, otpCode.trim(), displayName.trim());
      if (res.needsPhoneLink && step !== 'link-verify') {
        setPendingUser(res.user);
        setChallenge(null);
        setOtpCode('');
        setStep('link-phone');
        setInfo('Email verified! Now attach & verify your phone number so both are interconnected.');
        return;
      }
      onSuccess(res.user || pendingUser);
      onClose();
    } catch (err) {
      setError(err.message || 'Invalid OTP.');
    } finally {
      setBusy(false);
    }
  };

  const handleStaffLogin = async (e) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      const user = await api.login(staffUser, staffPass);
      onSuccess(user);
      onClose();
    } catch (err) {
      setError(err.message || 'Invalid staff credentials.');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="cr-otp-overlay" role="dialog" aria-modal="true" aria-label="Sign in to Cloud Rasoi" onClick={onClose}>
      <div className="cr-otp-card" onClick={(e) => e.stopPropagation()}>
        <button type="button" className="cr-otp-close" onClick={onClose} aria-label="Close sign in">
          <X size={20} />
        </button>

        <div className="cr-otp-head">
          <div className="cr-otp-badge"><ShieldCheck size={18} /> Passwordless OTP Sign In</div>
          <h2>
            {step === 'link-phone' || step === 'link-verify'
              ? 'Link Your Phone Number'
              : mode === 'forgot'
              ? 'Recover Account via OTP'
              : mode === 'staff-password'
              ? 'Staff Sign In'
              : 'Welcome to Cloud Rasoi'}
          </h2>
          <p>
            {step === 'link-phone' || step === 'link-verify'
              ? 'Your email is verified. Connect your mobile number so both stay linked on one account.'
              : mode === 'forgot'
              ? 'Enter your registered email ID or phone number. We will verify you instantly with a 6-digit OTP.'
              : mode === 'staff-password'
              ? 'For local kitchen manager, dispatcher, rider, and admin accounts.'
              : 'No passwords needed. Sign in fast using your phone number (primary) or email ID.'}
          </p>
        </div>

        {error && <div className="cr-otp-error">{error}</div>}
        {info && <div className="cr-otp-info">{info}</div>}

        {challenge?.demoOtp && (step === 'verify' || step === 'link-verify') && (
          <div className="cr-otp-preview">
            <CheckCircle2 size={16} />
            <span>
              Local Dev OTP for <strong>{challenge.maskedTarget}</strong>: <code>{challenge.demoOtp}</code>
            </span>
          </div>
        )}

        {mode === 'otp' && step === 'input' && (
          <>
            {phoneEmailEnabled && (
              <div style={{ marginBottom: '12px' }}>
                <button
                  type="button"
                  className="cr-otp-submit"
                  style={{ width: '100%' }}
                  disabled={busy}
                  onClick={handleContinueWithPhoneEmail}
                >
                  <Phone size={15} /> Continue with phone (Phone.Email)
                </button>
                <p style={{ fontSize: '11px', color: '#4f6b5c', marginTop: '6px', textAlign: 'center' }}>
                  Phone verification is handled securely by Phone.Email.
                </p>
              </div>
            )}

            <div className="cr-otp-tabs">
              <button
                type="button"
                className={channel === 'PHONE' ? 'active' : ''}
                onClick={() => { setChannel('PHONE'); setError(''); }}
              >
                <Phone size={15} /> Phone Number (Primary)
              </button>
              <button
                type="button"
                className={channel === 'EMAIL' ? 'active' : ''}
                onClick={() => { setChannel('EMAIL'); setError(''); }}
              >
                <Mail size={15} /> Email ID
              </button>
            </div>

            <form className="cr-otp-form" onSubmit={handleSendOtp}>
              {channel === 'PHONE' ? (
                <label>
                  Mobile Number (+91)
                  <input
                    id="otp-phone"
                    name="phone"
                    type="tel"
                    inputMode="numeric"
                    placeholder="9876543210"
                    value={phone}
                    onChange={(e) => setPhone(e.target.value)}
                    required
                    autoFocus
                  />
                </label>
              ) : (
                <label>
                  Email Address
                  <input
                    id="otp-email"
                    name="email"
                    type="email"
                    placeholder="you@example.com"
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    required
                    autoFocus
                  />
                </label>
              )}

              <label>
                Your Name (optional for new account)
                <input
                  id="otp-name"
                  name="displayName"
                  type="text"
                  placeholder="e.g. Saksham"
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                />
              </label>

              <button type="submit" className="cr-otp-submit" disabled={busy}>
                {busy ? 'Sending OTP...' : `Send ${channel === 'PHONE' ? 'Phone' : 'Email'} OTP`}
              </button>
            </form>

            <div className="cr-otp-links">
              <button type="button" className="cr-otp-subtle" onClick={() => resetTo('staff-password')}>
                <KeyRound size={12} /> Staff login
              </button>
            </div>
          </>
        )}

        {mode === 'forgot' && step === 'input' && (
          <form className="cr-otp-form" onSubmit={handleSendOtp}>
            <label>
              Registered Email ID or Phone Number
              <input
                id="forgot-identifier"
                name="identifier"
                type="text"
                placeholder="you@example.com or 9876543210"
                value={email || phone}
                onChange={(e) => {
                  const v = e.target.value;
                  if (v.includes('@')) { setEmail(v); setPhone(''); }
                  else { setPhone(v); setEmail(v); }
                }}
                required
                autoFocus
              />
            </label>
            <button type="submit" className="cr-otp-submit" disabled={busy}>
              {busy ? 'Sending Recovery OTP...' : 'Send Recovery OTP'}
            </button>
            <button type="button" className="cr-otp-back" onClick={() => resetTo('otp', 'PHONE')}>
              <ArrowLeft size={14} /> Back to Sign In
            </button>
          </form>
        )}

        {step === 'link-phone' && (
          <form className="cr-otp-form" onSubmit={handleSendOtp}>
            <label>
              Attach Mobile Number (+91)
              <input
                id="link-phone"
                name="linkPhone"
                type="tel"
                inputMode="numeric"
                placeholder="9876543210"
                value={phone}
                onChange={(e) => setPhone(e.target.value)}
                required
                autoFocus
              />
            </label>
            <button type="submit" className="cr-otp-submit" disabled={busy}>
              {busy ? 'Sending Phone OTP...' : 'Send Verification OTP to Phone'}
            </button>
          </form>
        )}

        {(step === 'verify' || step === 'link-verify') && (
          <form className="cr-otp-form" onSubmit={handleVerifyOtp}>
            <label>
              Enter 6-Digit OTP ({challenge?.maskedTarget})
              <input
                id="otp-code"
                name="otpCode"
                type="text"
                inputMode="numeric"
                maxLength={6}
                placeholder="123456"
                value={otpCode}
                onChange={(e) => setOtpCode(e.target.value.replace(/\D/g, '').slice(0, 6))}
                required
                autoFocus
                className="cr-otp-code-input"
              />
            </label>
            <button type="submit" className="cr-otp-submit" disabled={busy || otpCode.length !== 6}>
              {busy ? 'Verifying...' : (step === 'link-verify' ? 'Verify & Link Phone Number' : 'Verify OTP & Sign In')}
            </button>
            <button type="button" className="cr-otp-back" onClick={() => setStep(step === 'link-verify' ? 'link-phone' : 'input')}>
              <ArrowLeft size={14} /> Change {challenge?.channel === 'EMAIL' ? 'Email' : 'Phone Number'}
            </button>
          </form>
        )}

        {mode === 'staff-password' && (
          <form className="cr-otp-form" onSubmit={handleStaffLogin}>
            <label>
              Staff Username
              <input id="staff-user" name="staffUser" type="text" value={staffUser} onChange={(e) => setStaffUser(e.target.value)} required autoFocus />
            </label>
            <label>
              Password
              <input id="staff-pass" name="staffPass" type="password" value={staffPass} onChange={(e) => setStaffPass(e.target.value)} required />
            </label>
            <button type="submit" className="cr-otp-submit" disabled={busy}>
              {busy ? 'Signing in...' : 'Sign In as Staff'}
            </button>
            <button type="button" className="cr-otp-back" onClick={() => resetTo('otp', 'PHONE')}>
              <ArrowLeft size={14} /> Back to OTP Sign In
            </button>
          </form>
        )}
      </div>
    </div>
  );
}
