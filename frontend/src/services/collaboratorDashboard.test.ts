import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getCollaboratorDashboard } from './collaboratorDashboard';

vi.mock('./api', () => ({ apiRequest: vi.fn() }));

describe('getCollaboratorDashboard', () => {
  beforeEach(() => vi.clearAllMocks());

  it('consulta o BFF pelo período e deixa a identidade do colaborador para o token autenticado', async () => {
    vi.mocked(apiRequest).mockResolvedValue({});

    await getCollaboratorDashboard('BIMONTHLY');

    expect(apiRequest).toHaveBeenCalledWith(
      '/api/bff/dashboards/collaborator?period=BIMONTHLY',
      { signal: undefined },
    );
    expect(vi.mocked(apiRequest).mock.calls[0][0]).not.toContain('userId');
    expect(vi.mocked(apiRequest).mock.calls[0][0]).not.toContain('employeeId');
  });
});
