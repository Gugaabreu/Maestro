import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../store/authStore';
import { demoteManagerToCollaborator, promotePersonToManager } from './people';

describe('operações de perfil gerencial', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    useAuthStore.setState({ token: 'access-token', initialized: true });
  });

  afterEach(() => vi.unstubAllGlobals());

  it('promove pelo endpoint específico de gerentes', async () => {
    fetchMock.mockResolvedValue(new Response(JSON.stringify({ perfil: 'MANAGER' }), { status: 201 }));

    await promotePersonToManager('EMPRESA 1', 'PESSOA/1');

    expect(fetchMock.mock.calls[0][0]).toBe('/api/bff/admin/companies/EMPRESA%201/managers');
    expect(fetchMock.mock.calls[0][1]).toMatchObject({ method: 'POST' });
    expect(JSON.parse(fetchMock.mock.calls[0][1].body as string)).toEqual({
      funcionarioId: 'PESSOA/1', principal: false,
    });
  });

  it('despromove pelo endpoint específico sem enviar outro perfil arbitrário', async () => {
    fetchMock.mockResolvedValue(new Response(null, { status: 204 }));

    await demoteManagerToCollaborator('EMPRESA 1', 'PESSOA/1');

    expect(fetchMock.mock.calls[0][0]).toBe('/api/bff/admin/companies/EMPRESA%201/managers/PESSOA%2F1');
    expect(fetchMock.mock.calls[0][1]).toMatchObject({ method: 'DELETE' });
  });
});
