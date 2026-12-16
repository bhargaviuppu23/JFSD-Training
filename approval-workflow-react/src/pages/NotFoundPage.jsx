import { Link } from 'react-router-dom';

export default function NotFoundPage() {
  return (
    <div className="card empty">
      <h2>Page not found</h2>
      <p className="muted">There is no page at this address.</p>
      <Link to="/">Back to the dashboard</Link>
    </div>
  );
}
