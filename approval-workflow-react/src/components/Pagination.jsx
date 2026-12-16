const SIZES = [5, 10, 20, 50];

/** Works with PageResponseDto: { page, size, totalElements, totalPages, last }. Pages are 0-based. */
export default function Pagination({ page, onPage, onSize }) {
  if (!page) return null;
  const from = page.totalElements === 0 ? 0 : page.page * page.size + 1;
  const to = Math.min(page.totalElements, (page.page + 1) * page.size);
  return (
    <div className="pagination">
      <span className="muted small">{from}–{to} of {page.totalElements}</span>
      <div className="actions">
        {onSize && (
          <select value={page.size} onChange={(e) => onSize(e.target.value)} aria-label="Rows per page">
            {SIZES.map((s) => <option key={s} value={s}>{s} / page</option>)}
          </select>
        )}
        <button className="btn btn-ghost btn-small" disabled={page.page === 0} onClick={() => onPage(page.page - 1)}>← Previous</button>
        <span className="small">Page {page.totalPages === 0 ? 0 : page.page + 1} of {page.totalPages}</span>
        <button className="btn btn-ghost btn-small" disabled={page.last} onClick={() => onPage(page.page + 1)}>Next →</button>
      </div>
    </div>
  );
}
