import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { ApiError } from './api';
import { getAdminDashboard, getCollaboratorDashboard, getManagerDashboard, parseDashboardData } from './dashboards';

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return { ...original, apiRequest: vi.fn() };
});

const validDashboard = {
  period: 'BIMONTHLY',
  currentPeriod: { label: 'Atual', from: '2026-08-01', to: '2026-09-30' },
  previousPeriod: { label: 'Anterior', from: '2026-06-01', to: '2026-07-31' },
  metrics: {
    aiCalls: { value: 10, previousValue: 8, status: 'AVAILABLE', coveragePercent: 100 },
    tokensPerCall: { value: 500, previousValue: 520, status: 'AVAILABLE', coveragePercent: 95 },
    successRate: { value: 98, previousValue: 96, status: 'AVAILABLE', coveragePercent: 100 },
  },
};

describe('serviços de dashboard via BFF', () => {
  beforeEach(() => vi.clearAllMocks());

  it('usa rotas BFF específicas por perfil e período selecionado', async () => {
    await getAdminDashboard({ period: 'BIMONTHLY' });
    await getManagerDashboard({ period: 'QUARTERLY' });
    await getCollaboratorDashboard({ period: 'SEMESTERLY' });

    expect(apiRequest).toHaveBeenNthCalledWith(1, '/api/bff/dashboards/company-admin?period=BIMONTHLY', expect.objectContaining({ signal: undefined, parseResponse: expect.any(Function) }));
    expect(apiRequest).toHaveBeenNthCalledWith(2, '/api/bff/dashboards/manager?period=QUARTERLY', expect.objectContaining({ signal: undefined, parseResponse: expect.any(Function) }));
    expect(apiRequest).toHaveBeenNthCalledWith(3, '/api/bff/dashboards/collaborator?period=SEMESTERLY', expect.objectContaining({ signal: undefined, parseResponse: expect.any(Function) }));
  });

  it('não envia parâmetros de identidade ou escopo organizacional', async () => {
    await getCollaboratorDashboard({ period: 'BIMONTHLY' });

    const path = vi.mocked(apiRequest).mock.calls[0][0];
    expect(path).not.toMatch(/userId|employeeId|departmentId|companyId/i);
  });

  it('valida o contrato recebido antes de entregá-lo à interface', () => {
    expect(parseDashboardData(validDashboard)).toEqual(validDashboard);
    expect(() => parseDashboardData({ ...validDashboard, metrics: { aiCalls: validDashboard.metrics.aiCalls } }))
      .toThrow(ApiError);
    expect(() => parseDashboardData({
      ...validDashboard,
      metrics: {
        ...validDashboard.metrics,
        successRate: { value: 98, previousValue: 96, status: 'AVAILABLE', coveragePercent: 120 },
      },
    })).toThrow('contrato de dashboard inválido');
  });
});
