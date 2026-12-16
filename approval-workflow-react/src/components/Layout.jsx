import { Link, Outlet, useLocation } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import { RoleBadge } from './Badges.jsx';

/**
 * One menu per role. "mine=1" is a UI-only parameter: RequestListPage turns it into
 * assignedReviewerId=<my id>, because the Stage 5 API shows reviewers every request.
 */
const NAV = {
  USER: [
    { to: '/', label: 'Dashboard' },
    { to: '/requests', label: 'My requests' },
    { to: '/requests?status=DRAFT', label: 'Drafts' },
    { to: '/requests/new', label: 'New request' },
  ],
  REVIEWER: [
    { to: '/', label: 'Dashboard' },
    { to: '/requests?mine=1&status=PENDING', label: 'My queue' },
    { to: '/requests?mine=1', label: 'Assigned to me' },
    { to: '/requests', label: 'All requests' },
  ],
  ADMIN: [
    { to: '/', label: 'Dashboard' },
    { to: '/requests?status=ESCALATED', label: 'Escalated' },
    { to: '/requests?status=PENDING', label: 'Pending' },
    { to: '/requests', label: 'All requests' },
    { to: '/admin/users', label: 'Users' },
  ],
};

/** NavLink ignores the query string, so "My queue" and "All requests" would both be active. */
function isActive(to, location) {
  const [path, query] = to.split('?');
  if (location.pathname !== path) return false;
  if (query) return location.search === `?${query}`;
  // a plain link is active unless the current URL is exactly one of the menu's query links
  return !NAV_QUERIES.has(location.search);
}
const NAV_QUERIES = new Set(Object.values(NAV).flat().filter((i) => i.to.includes('?')).map((i) => `?${i.to.split('?')[1]}`));

export default function Layout() {
  const { user, logout } = useAuth();
  const location = useLocation();
  return (
    <div className="app">
      <header className="topbar">
        <Link to="/" className="brand">Approval<span>Flow</span></Link>
        <nav>
          {NAV[user.role].map((item) => (
            <Link key={item.label} to={item.to} className={isActive(item.to, location) ? 'active' : ''}>{item.label}</Link>
          ))}
        </nav>
        <div className="who">
          <RoleBadge role={user.role} />
          <span className="who-name">{user.name}</span>
          <button className="btn btn-ghost btn-small" onClick={logout}>Log out</button>
        </div>
      </header>
      <main className="content">
        <Outlet />
      </main>
    </div>
  );
}
