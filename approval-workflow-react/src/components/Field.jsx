/** Label + input + the error for that field (from the client check or from the server's 400). */
export default function Field({ label, error, hint, children }) {
  return (
    <label className={`field${error ? ' field-error' : ''}`}>
      <span className="field-label">{label}</span>
      {children}
      {error ? <span className="field-message">{error}</span>
        : hint ? <span className="field-hint">{hint}</span> : null}
    </label>
  );
}
