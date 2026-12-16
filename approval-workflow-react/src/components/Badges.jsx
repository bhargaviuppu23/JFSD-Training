import { relativeTime, titleCase } from '../utils/format.js';

export function StatusBadge({ status }) {
  return <span className={`badge status-${status?.toLowerCase()}`}>{titleCase(status)}</span>;
}

export function PriorityBadge({ priority }) {
  return <span className={`badge priority-${priority?.toLowerCase()}`}>{titleCase(priority)}</span>;
}

export function RoleBadge({ role }) {
  return <span className={`role-chip role-${role?.toLowerCase()}`}>{titleCase(role)}</span>;
}

/** SLA from SlaResponseDto { dueAt, breached, breachedAt }. "Overdue" is computed from the browser clock. */
export function SlaBadge({ sla, status }) {
  if (!sla?.dueAt) return <span className="muted">—</span>;
  if (sla.breached) return <span className="badge sla-breached">SLA breached</span>;
  if (status === 'PENDING') {
    const overdue = new Date(sla.dueAt) <= new Date();
    return <span className={`badge ${overdue ? 'sla-breached' : 'sla-ok'}`}>{overdue ? `overdue ${relativeTime(sla.dueAt).replace(' ago', '')}` : `due ${relativeTime(sla.dueAt)}`}</span>;
  }
  return <span className="badge sla-met">SLA met</span>;
}
