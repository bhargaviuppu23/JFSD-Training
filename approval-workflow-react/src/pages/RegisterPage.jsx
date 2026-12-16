import { useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { auth } from '../api/endpoints.js';
import { useAuth } from '../auth/AuthContext.jsx';
import Field from '../components/Field.jsx';
import { useToast } from '../components/Toast.jsx';

/** The same rules as RegisterRequestDto, checked early for a quick message. The server checks again. */
function validate(form) {
  const e = {};
  if (!form.name.trim()) e.name = 'Name is required';
  else if (form.name.trim().length > 100) e.name = 'At most 100 characters';
  if (!/^\S+@\S+\.\S+$/.test(form.email.trim())) e.email = 'Enter a valid email address';
  if (form.password.length < 8) e.password = 'At least 8 characters';
  if (form.confirm !== form.password) e.confirm = 'The passwords do not match';
  return e;
}

/** POST /api/auth/register. The server always gives the role USER - the client cannot choose it. */
export default function RegisterPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const [form, setForm] = useState({ name: '', email: '', password: '', confirm: '' });
  const [errors, setErrors] = useState({});
  const [error, setError] = useState(null);
  const [busy, setBusy] = useState(false);

  if (user) return <Navigate to="/" replace />;
  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value });

  async function onSubmit(e) {
    e.preventDefault();
    const clientErrors = validate(form);
    setErrors(clientErrors);
    setError(null);
    if (Object.keys(clientErrors).length) return;
    setBusy(true);
    try {
      await auth.register({ name: form.name.trim(), email: form.email.trim(), password: form.password });
      toast.show('Account created. You can log in now.');
      navigate('/login', { state: { email: form.email.trim() } });
    } catch (err) {
      setErrors(err.fieldErrors());
      setError(err.message);            // e.g. 400 "Email is already registered"
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-page">
      <form className="card auth-card" onSubmit={onSubmit} noValidate>
        <div className="brand brand-lg">Approval<span>Flow</span></div>
        <p className="muted">Create an account (role USER)</p>
        {error && <div className="alert alert-error">{error}</div>}
        <Field label="Full name" error={errors.name}><input value={form.name} onChange={set('name')} autoFocus /></Field>
        <Field label="Email" error={errors.email}><input type="email" value={form.email} onChange={set('email')} autoComplete="username" /></Field>
        <Field label="Password" error={errors.password} hint="At least 8 characters">
          <input type="password" value={form.password} onChange={set('password')} autoComplete="new-password" />
        </Field>
        <Field label="Repeat password" error={errors.confirm}>
          <input type="password" value={form.confirm} onChange={set('confirm')} autoComplete="new-password" />
        </Field>
        <button className="btn btn-primary btn-block" disabled={busy}>{busy ? 'Creating…' : 'Create account'}</button>
        <p className="muted small">Already registered? <Link to="/login">Log in</Link></p>
      </form>
    </div>
  );
}
