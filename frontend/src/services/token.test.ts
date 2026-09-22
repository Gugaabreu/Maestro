import { describe, expect, it } from 'vitest';
import { userFromAccessToken } from './token';

function token(roles: string[], companyId?: string) {
  const payload = btoa(JSON.stringify({
    sub: 'USER-1', roles, company_id: companyId,
    exp: Math.floor(Date.now() / 1000) + 300,
  })).replace(/=+$/, '');
  return `e30.${payload}.assinatura`;
}

describe('perfil técnico da sessão', () => {
  it('preserva TENANT_ADMIN para autorizar funcionalidades do tenant', () => {
    expect(userFromAccessToken(token(['TENANT_ADMIN'], 'COMP-1'))).toMatchObject({
      role: 'ADMIN', accessRole: 'TENANT_ADMIN', company: { id: 'COMP-1' },
    });
  });

  it('distingue o administrador global do administrador do tenant', () => {
    expect(userFromAccessToken(token(['PLATFORM_ADMIN']))).toMatchObject({
      role: 'ADMIN', accessRole: 'PLATFORM_ADMIN', company: null,
    });
  });

  it('normaliza somente a navegação do papel legado de colaborador', () => {
    expect(userFromAccessToken(token(['TENANT_USER'], 'COMP-1'))).toMatchObject({
      role: 'COLLABORATOR', accessRole: 'TENANT_USER',
    });
  });
});
