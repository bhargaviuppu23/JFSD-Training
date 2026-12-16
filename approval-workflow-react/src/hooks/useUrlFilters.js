import { useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';

/**
 * List pages keep their filters in the URL (?status=PENDING&priority=HIGH&page=1):
 * bookmarkable, shareable, survives refresh, and Back undoes a filter change.
 *   const { params, get, set, reset } = useUrlFilters();
 */
export default function useUrlFilters() {
  const [params, setParams] = useSearchParams();

  const get = useCallback((key, fallback = '') => params.get(key) ?? fallback, [params]);

  /** Set (or with '' / null remove) one parameter. Any filter change goes back to page 0. */
  const set = useCallback((key, value) => {
    setParams((prev) => {
      const next = new URLSearchParams(prev);
      if (value === '' || value == null) next.delete(key); else next.set(key, value);
      if (key !== 'page') next.delete('page');
      return next;
    });
  }, [setParams]);

  const reset = useCallback(() => setParams({}), [setParams]);

  return { params, get, set, reset };
}
