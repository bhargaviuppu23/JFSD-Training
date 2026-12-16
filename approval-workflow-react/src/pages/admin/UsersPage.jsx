import { useState } from 'react';
import { Link } from 'react-router-dom';
import { users } from '../../api/endpoints.js';
import { useAuth } from '../../auth/AuthContext.jsx';
import { RoleBadge } from '../../components/Badges.jsx';
import Field from '../../components/Field.jsx';
import Modal from '../../components/Modal.jsx';
import Pagination from '../../components/Pagination.jsx';
import Spinner from '../../components/Spinner.jsx';
import { useToast } from '../../components/Toast.jsx';
import useApi from '../../hooks/useApi.js';
import useUrlFilters from '../../hooks/useUrlFilters.js';

/** ADMIN: GET /api/users?page=&size= · PUT /api/users/{id} · PATCH /api/users/{id}/active */
export default function UsersPage() {
  const { user: me } = useAuth();
  const toast = useToast();
  const { get, set } = useUrlFilters();
  const query = { page: get('page', '0'), size: get('size', '10') };
  const { data: page, error, reload } = useApi(() => users.list(query), [query.page, query.size]);

  const [editing, setEditing] = useState(null);     // the user being edited, or null
  const [busyId, setBusyId] = useState(null);

  async function toggleActive(u) {
    setBusyId(u.id);
    try {
      const res = await users.setActive(u.id, !u.active);
      toast.show(`${res.data.name} is now ${res.data.active ? 'active' : 'inactive'}`);
      reload();
    } catch (err) {
      toast.show(err.message, 'error');
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div>
      <div className="page-head">
        <div>
          <h1>Users</h1>
          <p className="muted small mono api-line">GET /api/users?page={query.page}&amp;size={query.size}</p>
        </div>
      </div>

      {error && <div className="alert alert-error">{error.message}</div>}
      {!page && !error && <Spinner />}
      {page && (
        <div className="card table-card">
          <table className="table">
            <thead><tr><th>Name</th><th>Email</th><th>Role</th><th>Status</th><th>Active requests</th><th /></tr></thead>
            <tbody>
              {page.content.map((u) => (
                <tr key={u.id} className={u.active ? '' : 'row-muted'}>
                  <td><strong>{u.name}</strong></td>
                  <td className="mono">{u.email}</td>
                  <td><RoleBadge role={u.role} /></td>
                  <td>{u.active ? <span className="badge sla-met">Active</span> : <span className="badge">Inactive</span>}</td>
                  <td>{u.activeRequestCount}</td>
                  <td className="actions nowrap">
                    {u.role === 'USER' && <Link className="btn btn-ghost btn-small" to={`/requests?createdByUserId=${u.id}`}>Requests</Link>}
                    {u.role === 'REVIEWER' && <Link className="btn btn-ghost btn-small" to={`/requests?assignedReviewerId=${u.id}`}>Assigned</Link>}
                    <button className="btn btn-ghost btn-small" onClick={() => setEditing(u)}>Edit</button>
                    {u.id !== me.id && (
                      <button className={`btn btn-small ${u.active ? 'btn-ghost danger' : 'btn-success'}`} disabled={busyId === u.id}
                        onClick={() => toggleActive(u)}>
                        {u.active ? 'Deactivate' : 'Activate'}
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination page={page} onPage={(p) => set('page', String(p))} onSize={(s) => set('size', s)} />
        </div>
      )}

      {editing && (
        <EditUserDialog user={editing} onClose={() => setEditing(null)}
          onSaved={(saved) => { toast.show(`${saved.name} saved`); setEditing(null); reload(); }} />
      )}
    </div>
  );
}

function EditUserDialog({ user, onClose, onSaved }) {
  const [form, setForm] = useState({ name: user.name, email: user.email });
  const [errors, setErrors] = useState({});
  const [message, setMessage] = useState(null);
  const [busy, setBusy] = useState(false);

  async function save() {
    setBusy(true);
    setErrors({});
    setMessage(null);
    try {
      const res = await users.update(user.id, { name: form.name.trim(), email: form.email.trim() });
      onSaved(res.data);
    } catch (err) {
      setErrors(err.fieldErrors());
      setMessage(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <Modal title={`Edit ${user.name}`} onClose={onClose}
      footer={<>
        <button className="btn btn-ghost" onClick={onClose}>Cancel</button>
        <button className="btn btn-primary" disabled={busy} onClick={save}>Save</button>
      </>}>
      {message && <div className="alert alert-error">{message}</div>}
      <Field label="Name" error={errors.name}><input value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} autoFocus /></Field>
      <Field label="Email" error={errors.email}><input type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} /></Field>
      <p className="muted small">The role cannot be changed through the API (by design).</p>
    </Modal>
  );
}
