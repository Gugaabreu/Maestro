import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getAdminDashboard, getCollaboratorDashboard, getManagerDashboard } from './dashboards';

vi.mock('./api', () => ({ apiRequest: vi.fn() }));

describe('serviços de dashboard via BFF', () => {
  beforeEach(() => vi.clearAllMocks());

  it('usa rotas BFF específicas por perfil e período selecionado', async () => {
    await getAdminDashboard({ period: 'BIMONTHLY' });
    await getManagerDashboard({ period: 'QUARTERLY' });
    await getCollaboratorDashboard({ period: 'SEMESTERLY' });

    expect(apiRequest).toHaveBeenNthCalledWith(1, '/api/bff/dashboards/company-admin?period=BIMONTHLY', { signal: undefined });
    expect(apiRequest).toHaveBeenNthCalledWith(2, '/api/bff/dashboards/manager?period=QUARTERLY', { signal: undefined });
    expect(apiRequest).toHaveBeenNthCalledWith(3, '/api/bff/dashboards/collaborator?period=SEMESTERLY', { signal: undefined });
  });

  it('não envia parâmetros de identidade ou escopo organizacional', async () => {
    await getCollaboratorDashboard({ period: 'BIMONTHLY' });

    const path = vi.mocked(apiRequest).mock.calls[0][0];
    expect(path).not.toMatch(/userId|employeeId|departmentId|companyId/i);
  });
});
