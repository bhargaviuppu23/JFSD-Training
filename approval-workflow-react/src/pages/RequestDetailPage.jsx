import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { requests, users } from '../api/endpoints.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { PriorityBadge, SlaBadge, StatusBadge } from '../components/Badges.jsx';
import ErrorState from '../components/ErrorState.jsx';
import Field from '../components/Field.jsx';
import Modal from '../components/Modal.jsx';
import Spinner from '../components/Spinner.jsx';
import { useToast } from '../components/Toast.jsx';
import useApi from '../hooks/useApi.js';
import { formatDateTime, relativeTime, titleCase } from '../utils/format.js';
import { allowedActions } from '../utils/permissions.js';

/**
 * One request with its history. The buttons come from allowedActions() in utils/permissions.js,
 * which mirrors RequestService. The server checks every call again.
 */
export default function RequestDetailPage() {
  const { id } = useParams();
  const { user } = useAuth();
  const navigate = useNavigate();
  const toast = useToast();
  const { data: request, error, reload, setData } = useApi(() => requests.get(id), [id]);
  const [dialog, setDialog] = useState(null); // null | 'approve' | 'reject' | 'assign' | 'delete' | 'close' | 'archive' | 'escalate'
  const [busy, setBusy] = useState(false);

  /** Runs one workflow call. Success: the API returns the UPDATED request. */
  async function run(call) {
    setBusy(true);
    try {
      const res = await call();
      toast.show(res.message);                    // "Request approved", "Request submitted", ...
      setDialog(null);
      if (res.data && typeof res.data === 'object') setData(res.data); else navigate('/requests');
      return null;
    } catch (err) {
      if (Object.keys(err.fieldErrors()).length) return err;   // field error: the dialog shows it
      toast.show(err.message, 'error');           // 400 rule / 403 / 404, worded by the server
      setDialog(null);
      reload();                                   // the request may have changed meanwhile
      return err;
    } finally {
      setBusy(false);
    }
  }

  if (error) return <ErrorState error={error} backTo="/requests" backLabel="Back to the list" />;
  if (!request) return <Spinner />;

  const actions = allowedActions(request, user);
  const can = (action) => actions.includes(action);

  return (
    <div>
      <div className="page-head">
        <div>
          <Link to="/requests" className="small">← Requests</Link>
          <div className="mono muted">{request.requestNo}</div>
          <h1>{request.title}</h1>
          <div className="badges">
            <StatusBadge status={request.status} />
            <PriorityBadge priority={request.priority} />
            <span className="badge">{titleCase(request.category)}</span>
            {request.archived && <span className="badge status-archived">Archived · read-only</span>}
          </div>
        </div>
        <div className="actions">
          {can('EDIT') && <Link className="btn btn-ghost" to={`/requests/${id}/edit`}>Edit</Link>}
          {can('DELETE') && <button className="btn btn-ghost danger" onClick={() => setDialog('delete')}>Delete</button>}
          {can('SUBMIT') && <button className="btn btn-primary" disabled={busy} onClick={() => run(() => requests.submit(id))}>Submit for approval</button>}
          {can('APPROVE') && <button className="btn btn-success" onClick={() => setDialog('approve')}>Approve</button>}
          {can('REJECT') && <button className="btn btn-danger" onClick={() => setDialog('reject')}>Reject</button>}
          {can('ESCALATE') && <button className="btn btn-ghost danger" onClick={() => setDialog('escalate')}>Escalate</button>}
          {can('ASSIGN') && <button className="btn btn-ghost" onClick={() => setDialog('assign')}>{request.assignedReviewer ? 'Reassign' : 'Assign reviewer'}</button>}
          {can('CLOSE') && <button className="btn btn-primary" onClick={() => setDialog('close')}>Close</button>}
          {can('ARCHIVE') && <button className="btn btn-ghost" onClick={() => setDialog('archive')}>Archive</button>}
        </div>
      </div>

      <StatusHint request={request} user={user} actions={actions} />

      <div className="grid-detail">
        <div className="card">
          <h3>Details</h3>
          <p className="pre">{request.description}</p>
          <dl className="facts">
            <dt>Requested by</dt><dd>{request.createdBy.name}</dd>
            <dt>Reviewer</dt><dd>{request.assignedReviewer?.name || <span className="muted">not assigned yet</span>}</dd>
            <dt>Created</dt><dd>{formatDateTime(request.createdAt)}</dd>
            <dt>Submitted</dt><dd>{formatDateTime(request.submittedAt)}</dd>
            <dt>SLA due</dt>
            <dd>
              {formatDateTime(request.sla?.dueAt)} {request.sla && <SlaBadge sla={request.sla} status={request.status} />}
              {request.sla?.dueAt && request.status === 'PENDING' && <span className="muted small"> ({relativeTime(request.sla.dueAt)})</span>}
            </dd>
            {request.closedAt && (<><dt>Closed</dt><dd>{formatDateTime(request.closedAt)}</dd></>)}
          </dl>
          {request.decision && (
            <div className={`decision decision-${request.decision.outcome.toLowerCase()}`}>
              <strong>{titleCase(request.decision.outcome)}</strong> by {request.decision.by.name} ({titleCase(request.decision.by.role)}) · {formatDateTime(request.decision.at)}
              {request.decision.reason && <p>“{request.decision.reason}”</p>}
            </div>
          )}
        </div>

        <div className="card">
          <h3>History</h3>
          {request.history.length === 0 ? <p className="muted">No history yet.</p> : (
            <ol className="timeline">
              {request.history.map((h, i) => (
                <li key={i} className={`tl-${h.action.toLowerCase()}`}>
                  <div className="tl-title">
                    {titleCase(h.action)}
                    {h.fromStatus && h.fromStatus !== h.toStatus && <span className="muted"> · {titleCase(h.fromStatus)} → {titleCase(h.toStatus)}</span>}
                  </div>
                  <div className="muted small">{h.performedBy?.name} ({titleCase(h.performedBy?.role)}) · {formatDateTime(h.at)}</div>
                  {h.remarks && <div className="small">“{h.remarks}”</div>}
                </li>
              ))}
            </ol>
          )}
        </div>
      </div>

      {dialog === 'approve' && (
        <TextDialog title={`Approve ${request.requestNo}`} label="Note (optional)" confirm="Approve" tone="btn-success" busy={busy}
          onClose={() => setDialog(null)} onConfirm={(text) => run(() => requests.approve(id, text))} />
      )}
      {dialog === 'reject' && (
        <TextDialog title={`Reject ${request.requestNo}`} label="Reason (optional, but helps the requester)" confirm="Reject" tone="btn-danger" busy={busy}
          onClose={() => setDialog(null)} onConfirm={(text) => run(() => requests.reject(id, text))} />
      )}
      {dialog === 'assign' && (
        <AssignDialog request={request} busy={busy} onClose={() => setDialog(null)}
          onConfirm={(reviewerId) => run(() => requests.assign(id, reviewerId))} />
      )}
      {dialog === 'escalate' && (
        <ConfirmDialog title={`Escalate ${request.requestNo}?`} confirm="Escalate" tone="btn-danger" busy={busy}
          onClose={() => setDialog(null)} onConfirm={() => run(() => requests.escalate(id))}>
          The SLA due date has passed. Escalating marks the SLA as breached and moves the request to ESCALATED.
        </ConfirmDialog>
      )}
      {dialog === 'delete' && (
        <ConfirmDialog title={`Delete ${request.requestNo}?`} confirm="Delete draft" tone="btn-danger" busy={busy}
          onClose={() => setDialog(null)} onConfirm={() => run(() => requests.remove(id))}>
          The draft disappears from every list. It stays in the database, marked as deleted (soft delete).
        </ConfirmDialog>
      )}
      {dialog === 'close' && (
        <ConfirmDialog title={`Close ${request.requestNo}?`} confirm="Close request" tone="btn-primary" busy={busy}
          onClose={() => setDialog(null)} onConfirm={() => run(() => requests.close(id))}>
          A closed request is final. Only archiving is possible afterwards.
        </ConfirmDialog>
      )}
      {dialog === 'archive' && (
        <ConfirmDialog title={`Archive ${request.requestNo}?`} confirm="Archive" tone="btn-primary" busy={busy}
          onClose={() => setDialog(null)} onConfirm={() => run(() => requests.archive(id))}>
          The request is marked as archived and becomes read-only.
        </ConfirmDialog>
      )}
    </div>
  );
}

/** One sentence that explains the state to this user. */
function StatusHint({ request, user, actions }) {
  if (request.archived) return <div className="alert alert-info">This request is archived and read-only.</div>;
  if (request.status === 'DRAFT' && actions.includes('SUBMIT'))
    return <div className="alert alert-info">This is a draft. Submit it to start the approval and the SLA clock.</div>;
  if (user.role === 'ADMIN' && ['PENDING', 'ESCALATED'].includes(request.status) && !request.assignedReviewer)
    return <div className="alert alert-warn">No reviewer assigned yet. Assign one, or decide it yourself.</div>;
  if (request.status === 'ESCALATED')
    return <div className="alert alert-warn">The SLA was breached and the request was escalated.</div>;
  if (actions.length === 0)
    return <div className="alert alert-muted">No actions available for you on this request (read-only).</div>;
  return null;
}

function ConfirmDialog({ title, confirm, tone, busy, onClose, onConfirm, children }) {
  return (
    <Modal title={title} onClose={onClose}
      footer={<>
        <button className="btn btn-ghost" onClick={onClose}>Cancel</button>
        <button className={`btn ${tone}`} disabled={busy} onClick={onConfirm}>{confirm}</button>
      </>}>
      <p>{children}</p>
    </Modal>
  );
}

function TextDialog({ title, label, confirm, tone, busy, onClose, onConfirm }) {
  const [text, setText] = useState('');
  const [error, setError] = useState(null);
  async function submit() {
    const err = await onConfirm(text.trim());
    if (err?.fieldErrors().reason) setError(err.fieldErrors().reason);   // the server's message
  }
  return (
    <Modal title={title} onClose={onClose}
      footer={<>
        <button className="btn btn-ghost" onClick={onClose}>Cancel</button>
        <button className={`btn ${tone}`} disabled={busy} onClick={submit}>{confirm}</button>
      </>}>
      <Field label={label} error={error} hint={`${text.length}/1000`}>
        <textarea rows={3} maxLength={1000} value={text} onChange={(e) => setText(e.target.value)} autoFocus />
      </Field>
    </Modal>
  );
}

/** GET /api/users is ADMIN-only and has no role filter in Stage 5: filter the page in the browser. */
function AssignDialog({ request, busy, onClose, onConfirm }) {
  const { data } = useApi(() => users.list({ size: 100 }), []);
  const reviewers = (data?.content ?? []).filter((u) => u.role === 'REVIEWER' && u.active && u.id !== request.assignedReviewer?.userId);
  const [choice, setChoice] = useState('');
  const selected = choice || reviewers[0]?.id || '';
  return (
    <Modal title={`${request.assignedReviewer ? 'Reassign' : 'Assign'} ${request.requestNo}`} onClose={onClose}
      footer={<>
        <button className="btn btn-ghost" onClick={onClose}>Cancel</button>
        <button className="btn btn-primary" disabled={busy || !selected} onClick={() => onConfirm(selected)}>Assign</button>
      </>}>
      {request.assignedReviewer && <p className="muted">Currently assigned to {request.assignedReviewer.name}.</p>}
      {!data ? <Spinner /> : reviewers.length === 0 ? <p>No other active reviewer.</p> : (
        <Field label="Reviewer">
          <select value={selected} onChange={(e) => setChoice(e.target.value)}>
            {reviewers.map((r) => <option key={r.id} value={r.id}>{r.name} ({r.email})</option>)}
          </select>
        </Field>
      )}
    </Modal>
  );
}
