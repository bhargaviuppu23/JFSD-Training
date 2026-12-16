import { Link } from 'react-router-dom';

const TITLES = {
  0: 'Server not reachable',
  403: 'Not allowed',
  404: 'Not found',
};

/** A failed load, shown as a card: the server's own message + a way back. */
export default function ErrorState({ error, onRetry, backTo = '/', backLabel = 'Back to the dashboard' }) {
  return (
    <div className="card empty">
      <h2>{TITLES[error.status] || 'Something went wrong'}</h2>
      <p className="muted">{error.message}</p>
      <div className="actions center">
        {onRetry && <button className="btn btn-ghost" onClick={onRetry}>Try again</button>}
        <Link className="btn btn-ghost" to={backTo}>{backLabel}</Link>
      </div>
    </div>
  );
}
