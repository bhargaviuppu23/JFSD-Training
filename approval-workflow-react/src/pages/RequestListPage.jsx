import { Link, useNavigate } from 'react-router-dom';
import { requests, users } from '../api/endpoints.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { PriorityBadge, SlaBadge, StatusBadge } from '../components/Badges.jsx';
import Pagination from '../components/Pagination.jsx';
import Spinner from '../components/Spinner.jsx';
import useApi from '../hooks/useApi.js';
import useUrlFilters from '../hooks/useUrlFilters.js';
import { needsMe } from '../utils/permissions.js';
import { CATEGORIES, PRIORITIES, STATUSES, formatDateTime, titleCase } from '../utils/format.js';

// The query parameters GET /api/requests accepts (RequestController). Only these go to the API.
const API_KEYS = ['status', 'priority', 'category', 'createdByUserId', 'assignedReviewerId', 'page', 'size'];

/**
 * GET /api/requests - filtered and paged by the server, newest first.
 * The URL is the single source of truth: every filter is a query parameter.
 */
export default function RequestListPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { params, get, set, reset } = useUrlFilters();

  // URL -> API parameters. "mine=1" (UI only) becomes assignedReviewerId = my id.
  const query = { size: '10' };
  API_KEYS.forEach((k) => { if (params.get(k)) query[k] = params.get(k); });
  if (get('mine') === '1') query.assignedReviewerId = user.id;
  const key = new URLSearchParams(query).toString();         // changes only when the query changes
  const { data: page, error, loading } = useApi(() => requests.search(query), [key]);

  const title = user.role === 'USER' ? 'My requests' : get('mine') === '1' ? 'Assigned to me' : 'All requests';
  const activeFilters = ['status', 'priority', 'category', 'createdByUserId', 'assignedReviewerId', 'mine'].filter((k) => params.get(k)).length;

  return (
    <div>
      <div className="page-head">
        <div>
          <h1>{title}</h1>
          <p className="muted small mono api-line">GET /api/requests?{key}</p>
        </div>
        {user.role === 'USER' && <Link className="btn btn-primary" to="/requests/new">+ New request</Link>}
      </div>

      <div className="card filters">
        <select value={get('status')} onChange={(e) => set('status', e.target.value)} aria-label="Status">
          <option value="">Any status</option>
          {STATUSES.map((s) => <option key={s} value={s}>{titleCase(s)}</option>)}
        </select>
        <select value={get('priority')} onChange={(e) => set('priority', e.target.value)} aria-label="Priority">
          <option value="">Any priority</option>
          {PRIORITIES.map((p) => <option key={p} value={p}>{titleCase(p)}</option>)}
        </select>
        <select value={get('category')} onChange={(e) => set('category', e.target.value)} aria-label="Category">
          <option value="">Any category</option>
          {CATEGORIES.map((c) => <option key={c} value={c}>{titleCase(c)}</option>)}
        </select>
        {user.role === 'REVIEWER' && (
          <label className="check">
            <input type="checkbox" checked={get('mine') === '1'} onChange={(e) => set('mine', e.target.checked ? '1' : '')} /> Assigned to me
          </label>
        )}
        {user.role === 'ADMIN' && <AdminPeopleFilters get={get} set={set} />}
        {activeFilters > 0 && <button className="btn btn-ghost btn-small" onClick={reset}>Clear {activeFilters} filter(s)</button>}
      </div>

      {error && <div className="alert alert-error">{error.message}</div>}
      {!page && loading && <Spinner />}
      {page && (
        <div className={`card table-card${loading ? ' is-loading' : ''}`}>
          {page.content.length === 0 ? (
            <div className="empty"><p>No requests match these filters.</p></div>
          ) : (
            <table className="table clickable">
              <thead>
                <tr>
                  <th>Number</th><th>Title</th><th>Status</th><th>Priority</th>
                  {user.role !== 'USER' && <th>Requested by</th>}
                  <th>Reviewer</th><th>SLA</th><th>Created</th>
                </tr>
              </thead>
              <tbody>
                {page.content.map((r) => (
                  <tr key={r.id} onClick={() => navigate(`/requests/${r.id}`)}>
                    <td className="mono">{r.requestNo}</td>
                    <td>
                      {r.title}
                      {needsMe(r, user) && <span className="todo">action needed</span>}
                      {r.archived && <span className="badge status-archived">archived</span>}
                    </td>
                    <td><StatusBadge status={r.status} /></td>
                    <td><PriorityBadge priority={r.priority} /></td>
                    {user.role !== 'USER' && <td>{r.createdBy.name}</td>}
                    <td>{r.assignedReviewer?.name || <span className="muted">—</span>}</td>
                    <td><SlaBadge sla={r.sla} status={r.status} /></td>
                    <td className="muted nowrap">{formatDateTime(r.createdAt)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          <Pagination page={page} onPage={(p) => set('page', String(p))} onSize={(s) => set('size', s)} />
        </div>
      )}
    </div>
  );
}

/** ADMIN only: createdByUserId and assignedReviewerId. GET /api/users is ADMIN-only too. */
function AdminPeopleFilters({ get, set }) {
  const { data } = useApi(() => users.list({ size: 100 }), []);
  const people = data?.content ?? [];
  return (
    <>
      <label className="inline">Created by
        <select value={get('createdByUserId')} onChange={(e) => set('createdByUserId', e.target.value)}>
          <option value="">anyone</option>
          {people.filter((p) => p.role === 'USER').map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
      </label>
      <label className="inline">Reviewer
        <select value={get('assignedReviewerId')} onChange={(e) => set('assignedReviewerId', e.target.value)}>
          <option value="">anyone</option>
          {people.filter((p) => p.role === 'REVIEWER').map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
      </label>
    </>
  );
}
