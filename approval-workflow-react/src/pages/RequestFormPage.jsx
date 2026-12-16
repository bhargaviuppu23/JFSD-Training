import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { requests } from '../api/endpoints.js';
import ErrorState from '../components/ErrorState.jsx';
import Field from '../components/Field.jsx';
import Spinner from '../components/Spinner.jsx';
import { useToast } from '../components/Toast.jsx';
import useApi from '../hooks/useApi.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { CATEGORIES, PRIORITIES, titleCase } from '../utils/format.js';
import { allowedActions } from '../utils/permissions.js';

const EMPTY = { title: '', description: '', category: 'IT', priority: 'MEDIUM' };

/** Same limits as CreateRequestDto / UpdateRequestDto. The server checks again (400 + errors). */
function validate(form) {
  const e = {};
  if (!form.title.trim()) e.title = 'Title is required';
  else if (form.title.trim().length > 120) e.title = 'At most 120 characters';
  if (!form.description.trim()) e.description = 'Description is required';
  else if (form.description.trim().length > 2000) e.description = 'At most 2000 characters';
  return e;
}

/** /requests/new -> POST (creates a DRAFT).  /requests/:id/edit -> GET + PUT (DRAFT only). */
export default function RequestFormPage() {
  const { id } = useParams();
  const editing = Boolean(id);
  const navigate = useNavigate();
  const toast = useToast();
  const { user } = useAuth();
  const existing = useApi(() => (editing ? requests.get(id) : Promise.resolve({ data: null })), [id]);
  const [form, setForm] = useState(EMPTY);
  const [errors, setErrors] = useState({});
  const [busy, setBusy] = useState(false);

  // copy the loaded request into the form once it arrives
  useEffect(() => {
    const r = existing.data;
    if (r) setForm({ title: r.title, description: r.description, category: r.category, priority: r.priority });
  }, [existing.data]);

  const set = (key) => (e) => setForm({ ...form, [key]: e.target.value });

  async function onSubmit(e) {
    e.preventDefault();
    const clientErrors = validate(form);
    setErrors(clientErrors);
    if (Object.keys(clientErrors).length) return;
    setBusy(true);
    const body = { ...form, title: form.title.trim(), description: form.description.trim() };
    try {
      const res = editing ? await requests.update(id, body) : await requests.create(body);
      toast.show(editing ? 'Changes saved' : `Draft ${res.data.requestNo} created — submit it when ready`);
      navigate(`/requests/${res.data.id}`);
    } catch (err) {
      setErrors(err.fieldErrors());
      if (!Object.keys(err.fieldErrors()).length) toast.show(err.message, 'error');   // not about one field
    } finally {
      setBusy(false);
    }
  }

  if (existing.error) return <ErrorState error={existing.error} backTo="/requests" backLabel="Back to the list" />;
  if (editing && !existing.data) return <Spinner />;
  if (editing && !allowedActions(existing.data, user).includes('EDIT')) {
    return <ErrorState error={{ status: 400, message: `${existing.data.requestNo} is ${existing.data.status} and can no longer be edited.` }}
      backTo={`/requests/${id}`} backLabel="Back to the request" />;
  }

  return (
    <div className="narrow">
      <div className="page-head">
        <h1>{editing ? `Edit ${existing.data.requestNo}` : 'New request'}</h1>
      </div>
      <form className="card" onSubmit={onSubmit} noValidate>
        <Field label="Title" error={errors.title} hint={`${form.title.length}/120`}>
          <input value={form.title} onChange={set('title')} maxLength={120} autoFocus />
        </Field>
        <Field label="Description" error={errors.description} hint={`${form.description.length}/2000`}>
          <textarea rows={6} value={form.description} onChange={set('description')} maxLength={2000} />
        </Field>
        <div className="row-2">
          <Field label="Category" error={errors.category}>
            <select value={form.category} onChange={set('category')}>
              {CATEGORIES.map((c) => <option key={c} value={c}>{titleCase(c)}</option>)}
            </select>
          </Field>
          <Field label="Priority" error={errors.priority} hint="Sets the SLA when you submit">
            <select value={form.priority} onChange={set('priority')}>
              {PRIORITIES.map((p) => <option key={p} value={p}>{titleCase(p)}</option>)}
            </select>
          </Field>
        </div>
        <div className="form-actions">
          <span className="muted small">Saved as a DRAFT. Nobody sees it until you submit.</span>
          <Link className="btn btn-ghost" to={editing ? `/requests/${id}` : '/requests'}>Cancel</Link>
          <button className="btn btn-primary" disabled={busy}>{busy ? 'Saving…' : editing ? 'Save changes' : 'Save draft'}</button>
        </div>
      </form>
    </div>
  );
}
