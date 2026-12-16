import { useState } from 'react';
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import Field from '../components/Field.jsx';

// Sample data accounts (Stage 8, users.json). Every password is Password@123.
const DEMO_ACCOUNTS = [
  { email: 'admin@approvalflow.test', name: 'Priya', role: 'ADMIN' },
  { email: 'ravi.reviewer@approvalflow.test', name: 'Ravi', role: 'REVIEWER' },
  { email: 'meena.reviewer@approvalflow.test', name: 'Meena', role: 'REVIEWER' },
  { email: 'asha@approvalflow.test', name: 'Asha', role: 'USER' },
  { email: 'karthik@approvalflow.test', name: 'Karthik', role: 'USER' },
  { email: 'divya@approvalflow.test', name: 'Divya', role: 'USER' },
  { email: 'suresh@approvalflow.test', name: 'Suresh', role: 'inactive' },
];

export default function LoginPage() {
  const { user, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ email: location.state?.email || '', password: '' });
  const [error, setError] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const [busy, setBusy] = useState(false);

  if (user) return <Navigate to={location.state?.from || '/'} replace />;

  async function onSubmit(e) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    setFieldErrors({});
    try {
      await login(form.email.trim(), form.password);
      navigate(location.state?.from || '/', { replace: true });
    } catch (err) {
      setError(err.message);              // "Invalid email or password", "User account is inactive"
      setFieldErrors(err.fieldErrors());  // 400: { email: "must be a well-formed email address" }
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-page">
      <form className="card auth-card" onSubmit={onSubmit} noValidate>
        <div className="brand brand-lg">Approval<span>Flow</span></div>
        <p className="muted">Sign in to the approval workflow</p>
        {error && <div className="alert alert-error">{error}</div>}
        <Field label="Email" error={fieldErrors.email}>
          <input type="email" autoComplete="username" autoFocus value={form.email}
            onChange={(e) => setForm({ ...form, email: e.target.value })} />
        </Field>
        <Field label="Password" error={fieldErrors.password}>
          <input type="password" autoComplete="current-password" value={form.password}
            onChange={(e) => setForm({ ...form, password: e.target.value })} />
        </Field>
        <button className="btn btn-primary btn-block" disabled={busy}>{busy ? 'Signing in…' : 'Log in'}</button>
        <p className="muted small">No account yet? <Link to="/register">Register</Link></p>

        <div className="demo-accounts">
          <div className="small muted">Sample accounts · password <code>Password@123</code></div>
          {DEMO_ACCOUNTS.map((a) => (
            <button type="button" key={a.email} className="chip"
              onClick={() => setForm({ email: a.email, password: 'Password@123' })}>
              {a.name} <span className="muted">· {a.role}</span>
            </button>
          ))}
        </div>
      </form>
    </div>
  );
}
