import { Navigate, useLocation } from 'react-router-dom';
import { useAuth } from './AuthContext.jsx';
import Spinner from '../components/Spinner.jsx';

/**
 * Guards a page.  Not logged in -> /login (and back here afterwards).
 * Wrong role -> a message. The API would answer 403 anyway: this is convenience, not security.
 */
export default function RequireAuth({ roles, children }) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) return <Spinner label="Checking your session…" />;
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  if (roles && !roles.includes(user.role)) {
    return (
      <div className="card empty">
        <h2>Not available for your role</h2>
        <p className="muted">This page is for {roles.join(' / ')} only.</p>
      </div>
    );
  }
  return children;
}
