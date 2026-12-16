import axios from 'axios';

/**
 * Every failed call becomes an ApiError with the backend's ApiErrorResponse fields:
 *   { success:false, message, status, path, timestamp, errors: { field: "message" } }
 */
// A plain factory function - no classes anywhere in this project.
export function createApiError(message, status, errors = {}) {
  const apiError = new Error(message);
  apiError.status = status;                    // 0 = the server could not be reached
  apiError.errors = errors || {};              // 400 from @Valid: { title: "must not be blank", ... }
  apiError.fieldErrors = () => apiError.errors; // ready for <Field error={...}>
  return apiError;
}

/**
 * One Axios instance for the whole app.
 *  withCredentials  the browser sends the cookies (accessToken = JWT, XSRF-TOKEN)
 *  xsrfCookieName / xsrfHeaderName
 *                   on POST/PUT/PATCH/DELETE Axios copies the XSRF-TOKEN cookie into the
 *                   X-XSRF-TOKEN header - exactly what Spring Security's CSRF filter checks.
 * JavaScript never sees the JWT: the accessToken cookie is HttpOnly.
 */
const api = axios.create({
  baseURL: '/api',
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
});

// Spring Security rejects POST / PUT / PATCH / DELETE without the CSRF token (403).
// If the XSRF-TOKEN cookie does not exist yet (first visit, cookie cleared, a click faster than
// the start-up call), fetch it first. The browser stores the cookie; Axios then copies it.
const UNSAFE = ['post', 'put', 'patch', 'delete'];
api.interceptors.request.use(async (config) => {
  if (UNSAFE.includes(config.method) && !document.cookie.includes('XSRF-TOKEN=')) {
    await axios.get('/api/auth/csrf', { withCredentials: true });
  }
  return config;
});

// client.js is a plain module, not a component: it cannot call useNavigate or useAuth.
// The AuthProvider hands it a function to call when the session is over.
let onSessionExpired = () => {};
export function setSessionExpiredHandler(handler) {
  onSessionExpired = handler;
}

// 401 from these URLs is NOT an expired session: a wrong password, or "nobody is logged in yet".
const NO_SESSION_URLS = ['/auth/', '/users/me'];

api.interceptors.response.use(
  (response) => response.data, // callers get the envelope { success, message, data, timestamp }
  (error) => {
    const status = error.response?.status ?? 0;
    const body = error.response?.data;
    const message = body?.message
      ?? (status === 0 ? 'Cannot reach the server. The Render backend may be waking up - wait a minute and try again.' : `Unexpected error (${status})`);
    const apiError = createApiError(message, status, body?.errors);

    const url = error.config?.url ?? '';
    if (status === 401 && !NO_SESSION_URLS.some((u) => url.startsWith(u))) {
      onSessionExpired(message); // token expired, logged out in another tab, account deactivated
    }
    return Promise.reject(apiError); // the page that called still gets the error
  },
);

export default api;
