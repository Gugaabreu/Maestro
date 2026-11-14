/** Tipos e regras compartilhadas pelo fluxo de autenticação. */
export type UserRole = 'ADMIN' | 'MANAGER' | 'COLLABORATOR';
export type AccessRole = 'PLATFORM_ADMIN' | 'TENANT_ADMIN' | 'MANAGER' | 'COLLABORATOR' | 'TENANT_USER';

export interface AuthenticatedUser {
  id: string;
  name: string;
  avatarDataUrl?: string | null;
  role: UserRole;
  accessRole?: AccessRole;
  company: {
    id: string;
    name: string;
  } | null;
  department?: { id: string; name: string } | null;
}

export const roleLabel: Record<UserRole, string> = {
  ADMIN: 'Administrador',
  MANAGER: 'Gestor',
  COLLABORATOR: 'Colaborador',
};

export const dashboardPathByRole: Record<UserRole, string> = {
  ADMIN: '/admin/inicio',
  MANAGER: '/gestor/dashboard',
  COLLABORATOR: '/colaborador/dashboard',
};

export function getInitials(name: string) {
  // O cabeçalho usa no máximo duas iniciais para manter o avatar compacto.
  return name
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((part) => part[0])
    .join('')
    .toUpperCase();
}
