/** Protege uma página exigindo autenticação e um papel específico. */
import type { PropsWithChildren } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useAuthStore } from '../store/authStore';
import { dashboardPathByRole, type AccessRole, type UserRole } from '../types/auth';

interface RoleRouteProps extends PropsWithChildren {
  allowedRoles: UserRole[];
  allowedAccessRoles?: AccessRole[];
}

/** Client-side route guard. The API remains the source of truth for authorization. */
export function RoleRoute({ allowedRoles, allowedAccessRoles, children }: RoleRouteProps) {
  const token = useAuthStore((state) => state.token);
  const user = useAuthStore((state) => state.user);
  const location = useLocation();

  if (!token || !user) {
    return <Navigate to="/login" replace state={{ from: location }} />;
  }

  if (!allowedRoles.includes(user.role)
    || (allowedAccessRoles && (!user.accessRole || !allowedAccessRoles.includes(user.accessRole)))) {
    // Usuários autenticados não voltam ao login: são enviados ao dashboard
    // correspondente ao próprio papel.
    return <Navigate to={dashboardPathByRole[user.role]} replace />;
  }

  return children;
}
