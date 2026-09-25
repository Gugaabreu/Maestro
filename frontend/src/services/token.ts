import type { AuthenticatedUser } from '../types/auth';

interface AccessTokenClaims {
  sub?: unknown;
  name?: unknown;
  preferred_username?: unknown;
  company_id?: unknown;
  roles?: unknown;
  exp?: unknown;
}

function decodeJwtClaims(token: string): AccessTokenClaims {
  const encodedPayload = token.split('.')[1];
  if (!encodedPayload) throw new Error('O token de acesso retornado é inválido.');

  try {
    const base64 = encodedPayload.replace(/-/g, '+').replace(/_/g, '/')
      .padEnd(Math.ceil(encodedPayload.length / 4) * 4, '=');
    const bytes = atob(base64);
    const json = decodeURIComponent(
      Array.from(bytes, (character) => `%${character.charCodeAt(0).toString(16).padStart(2, '0')}`).join(''),
    );
    return JSON.parse(json) as AccessTokenClaims;
  } catch {
    throw new Error('O token de acesso retornado é inválido.');
  }
}

/** Converte as claims do backend no contexto usado apenas para navegação da UI. */
export function userFromAccessToken(token: string): AuthenticatedUser {
  const claims = decodeJwtClaims(token);
  const roles = Array.isArray(claims.roles)
    ? claims.roles.filter((role): role is string => typeof role === 'string')
    : [];

  if (typeof claims.sub !== 'string' || !claims.sub.trim()) {
    throw new Error('O token de acesso não identifica o usuário.');
  }
  if (typeof claims.exp !== 'number' || claims.exp * 1000 <= Date.now()) {
    throw new Error('O token de acesso retornado está expirado ou não possui expiração.');
  }

  const isPlatformAdmin = roles.includes('PLATFORM_ADMIN');
  const isTenantAdmin = roles.includes('TENANT_ADMIN');
  const isManager = roles.includes('MANAGER');
  const isCollaborator = roles.includes('COLLABORATOR') || roles.includes('TENANT_USER');
  if (!isPlatformAdmin && !isTenantAdmin && !isManager && !isCollaborator) {
    throw new Error('O perfil retornado pelo servidor ainda não é suportado.');
  }

  const companyId = typeof claims.company_id === 'string' ? claims.company_id.trim() : '';
  if (!isPlatformAdmin && !companyId) {
    throw new Error('O token de acesso não identifica a empresa do usuário.');
  }
  const claimName = typeof claims.name === 'string'
    ? claims.name.trim()
    : typeof claims.preferred_username === 'string' ? claims.preferred_username.trim() : '';

  return {
    id: claims.sub,
    name: claimName || (isPlatformAdmin ? 'Administrador global' : 'Usuário'),
    role: isPlatformAdmin || isTenantAdmin ? 'ADMIN' : isManager ? 'MANAGER' : 'COLLABORATOR',
    accessRole: isPlatformAdmin
      ? 'PLATFORM_ADMIN'
      : isTenantAdmin
        ? 'TENANT_ADMIN'
        : isManager
          ? 'MANAGER'
          : roles.includes('COLLABORATOR') ? 'COLLABORATOR' : 'TENANT_USER',
    company: isPlatformAdmin ? null : { id: companyId, name: companyId },
  };
}
