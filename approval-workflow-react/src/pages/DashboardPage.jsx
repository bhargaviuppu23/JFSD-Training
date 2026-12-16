import { Link } from 'react-router-dom';
import { requests } from '../api/endpoints.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { PriorityBadge, SlaBadge, StatusBadge } from '../components/Badges.jsx';
import ErrorState from '../components/ErrorState.jsx';
import Spinner from '../components/Spinner.jsx';
import useApi from '../hooks/useApi.js';
import { STATUSES, titleCase } from '../utils/format.js';

/** What each role should look at first. mine = only requests assigned to me (REVIEWER). */
const FOCUS = {
  USER: { title: 'Your drafts', query: { status: 'DRAFT' }, more: '/requests?status=DRAFT', scope: 'Your own requests' },
  REVIEWER: { title: 'Waiting for your decision', query: { status: 'PENDING' }, mine: true, more: '/requests?mine=1&status=PENDING', scope: 'Requests assigned to you' },
  ADMIN: { title: 'Escalated — needs an admin decision', query: { status: 'ESCALATED' }, more: '/requests?status=ESCALATED', scope: 'All requests' },
};

/**
 * The Stage 5 API has no summary endpoint, so the dashboard asks the list endpoint once per
 * status with size=1 and reads totalElements. Promise.all runs the six calls in parallel.
 */
async function loadCounts(scope) {
  const results = await Promise.all(STATUSES.map((status) => requests.search({ ...scope, status, size: 1 })));
  const byStatus = Object.fromEntries(STATUSES.map((s, i) => [s, results[i].data.totalElements]));
  const total = Object.values(byStatus).reduce((a, b) => a + b, 0);
  return { data: { byStatus, total } };   // same shape as an API envelope, for useApi
}

export default function DashboardPage() {
  const { user } = useAuth();
  const focus = FOCUS[user.role];
  const scope = focus.mine ? { assignedReviewerId: user.id } : {};
  const counts = useApi(() => loadCounts(scope), [user.id]);
  const list = useApi(() => requests.search({ ...focus.query, ...scope, size: 5 }), [user.id]);

  if (counts.error) return <ErrorState error={counts.error} onRetry={counts.reload} />;
  if (!counts.data) return <Spinner />;
  const { byStatus, total } = counts.data;
  const link = (query) => `/requests?${focus.mine ? 'mine=1&' : ''}${query}`;

  return (
    <div>
      <div className="page-head">
        <div>
          <h1>Hello, {user.name.split(' ')[0]}</h1>
          <p className="muted">{focus.scope}</p>
        </div>
        {user.role === 'USER' && <Link className="btn btn-primary" to="/requests/new">+ New request</Link>}
      </div>

      <div className="tiles">
        <Tile label="Total" value={total} to={link('')} />
        <Tile label="Drafts" value={byStatus.DRAFT} to={link('status=DRAFT')} />
        <Tile label="Pending" value={byStatus.PENDING} to={link('status=PENDING')} />
        <Tile label="Escalated" value={byStatus.ESCALATED} to={link('status=ESCALATED')} tone={byStatus.ESCALATED ? 'danger' : ''} />
      </div>

      <div className="grid-2">
        <Bars title="By status" data={byStatus} link={link} />
        <div className="card table-card">
          <div className="card-head">
            <h3>{focus.title}</h3>
            <Link to={focus.more} className="small">See all →</Link>
          </div>
          {list.loading && !list.data ? <Spinner /> : list.error ? <p className="alert alert-error">{list.error.message}</p>
            : list.data.content.length === 0 ? <p className="empty muted">Nothing here.</p> : (
              <table className="table">
                <tbody>
                  {list.data.content.map((r) => (
                    <tr key={r.id}>
                      <td><Link to={`/requests/${r.id}`}>{r.title}</Link><div className="mono muted small">{r.requestNo}</div></td>
                      <td><StatusBadge status={r.status} /></td>
                      <td><PriorityBadge priority={r.priority} /></td>
                      <td><SlaBadge sla={r.sla} status={r.status} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
        </div>
      </div>
    </div>
  );
}

function Tile({ label, value, to, tone = '' }) {
  return (
    <Link to={to} className={`card tile link-tile ${tone && `tile-${tone}`}`}>
      <div className="tile-value">{value}</div>
      <div className="tile-label">{label}</div>
    </Link>
  );
}

/** A tiny bar chart in CSS. Each row links to the list filtered by that status. */
function Bars({ title, data, link }) {
  const max = Math.max(1, ...Object.values(data));
  return (
    <div className="card">
      <h3>{title}</h3>
      {STATUSES.map((key) => (
        <Link key={key} to={link(`status=${key}`)} className="bar-row">
          <span className="bar-label">{titleCase(key)}</span>
          <span className="bar-track">
            <span className={`bar-fill status-${key.toLowerCase()}`} style={{ width: `${(data[key] / max) * 100}%` }} />
          </span>
          <span className="bar-value">{data[key]}</span>
        </Link>
      ))}
    </div>
  );
}
