import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { auth } from '../api/endpoints.js';
import { setSessionExpiredHandler } from '../api/client.js';
import { useToast } from '../components/Toast.jsx';

const AuthContext = createContext(null);

/**
 * Who is logged in? JavaScript cannot read the HttpOnly cookie, so the app asks the server:
 *   page load  -> GET /api/auth/csrf (XSRF-TOKEN cookie) -> GET /api/users/me (200 = logged in, 401 = not)
 *   login      -> POST /api/auth/login: the server sets the cookie, the body has the user
 *   logout     -> POST /api/auth/logout: the server clears the cookie
 */
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const navigate = useNavigate();
  const toast = useToast();

  useEffect(() => {
    auth.csrf()
      .then(() => auth.me())
      .then((res) => setUser(res.data))
      .catch(() => setUser(null))
      .finally(() => setLoading(false));
  }, []);

  useEffect(() => {
    setSessionExpiredHandler((message) => {
      setUser(null);
      toast.show(`${message.replace(/\.$/, '')}. Please log in again.`, 'error');
      navigate('/login', { replace: true });
    });
  }, [navigate, toast]);

  const login = useCallback(async (email, password) => {
    const res = await auth.login(email, password);
    setUser(res.data.user);
    return res.data.user;
  }, []);

  const logout = useCallback(async () => {
    try {
      await auth.logout();
    } catch {
      // already logged out on the server - clear the UI anyway
    } finally {
      setUser(null);
      navigate('/login', { replace: true });
    }
  }, [navigate]);

  const value = useMemo(() => ({
    user,
    loading,
    login,
    logout,
    hasRole: (...roles) => !!user && roles.includes(user.role),
  }), [user, loading, login, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  return useContext(AuthContext);
}
