export const STATUSES = ['DRAFT', 'PENDING', 'ESCALATED', 'APPROVED', 'REJECTED', 'CLOSED'];
export const PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
export const CATEGORIES = ['IT', 'HR', 'PROCUREMENT', 'FINANCE', 'GENERAL'];

/** "PROCUREMENT" -> "Procurement". Short codes (IT, HR) stay as they are. */
export function titleCase(value) {
  if (!value) return '';
  if (value.length <= 2) return value;
  return value.charAt(0) + value.slice(1).toLowerCase().replaceAll('_', ' ');
}

export function formatDateTime(iso) {
  if (!iso) return '—';
  return new Date(iso).toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' });
}

/** "in 2d 4h" / "3h 10m ago" relative to now (display only - the server decides). */
export function relativeTime(iso) {
  if (!iso) return '';
  const diff = new Date(iso).getTime() - Date.now();
  const minutes = Math.round(Math.abs(diff) / 60000);
  const d = Math.floor(minutes / 1440);
  const h = Math.floor((minutes % 1440) / 60);
  const m = minutes % 60;
  const text = d ? `${d}d ${h}h` : h ? `${h}h ${m}m` : `${m}m`;
  return diff >= 0 ? `in ${text}` : `${text} ago`;
}
