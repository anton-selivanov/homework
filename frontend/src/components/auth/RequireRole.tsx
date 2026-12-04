import { Navigate } from 'react-router-dom';
import type { Role } from '../../types';
import { useUser } from '../../context/UserContext';
import { hasRole } from '../../domain/permissions';

interface RequireRoleProps {
  /** The minimum role required to render the route. */
  role: Role;
  children: React.ReactNode;
}

/**
 * Route guard that renders `children` only when the current user has the
 * required role, otherwise redirects to the home page.
 *
 * Centralizes the repeated `role === 'X' ? <Page/> : <Navigate/>` pattern so
 * the route table in `AppShell.tsx` stays declarative.
 */
export default function RequireRole({ role, children }: RequireRoleProps) {
  const { role: userRole } = useUser();

  if (!hasRole(userRole, role)) {
    return <Navigate to="/" replace />;
  }

  return <>{children}</>;
}
