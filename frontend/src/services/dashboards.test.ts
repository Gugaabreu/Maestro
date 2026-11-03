import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { ApiError } from './api';
import {
  getAdminDashboard, getAdminDashboardFilterOptions, getCollaboratorDashboard,
  getManagerDashboard, getPlatformAdminDashboard, getPlatformAdminDashboardFilterOptions, parseDashboardData,
} from './dashboards';

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return { ...original, apiRequest: vi.fn() };
});

const metric = {
  metricId: 'MET-01', valor: 0, unidade: 'CHAMADAS', status: 'CONCLUSIVO',
  cobertura: { total: 0, comDadosObrigatorios: 0, percentual: null, completa: false, observacao: 'Sem registros.' },
};
const validDashboard = {
  period: 'QUARTERLY', formulaVersion: '1.0-rc6', previousFormulaVersion: '1.0-rc6',
  currentPeriod: { inicioInclusivo: '2026-07-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
  previousPeriod: { inicioInclusivo: '2026-04-01T00:00:00', fimExclusivo: '2026-07-01T00:00:00' },
  metrics: [{ metricId: 'MET-01', atual: metric, anterior: { ...metric, valor: 5 } }],
};

describe('serviços de dashboard via BFF', () => {
  beforeEach(() => vi.clearAllMocks());

  it('envia período e filtros aprovados para as rotas BFF de cada perfil', async () => {
    await getAdminDashboard({ period: 'BIMONTHLY', departmentId: 'DEP-1' });
    await getManagerDashboard({ period: 'QUARTERLY' });
    await getCollaboratorDashboard({ period: 'SEMESTERLY' });

    expect(apiRequest).toHaveBeenNthCalledWith(1, '/api/bff/dashboards/company-admin?period=BIMONTHLY&departmentId=DEP-1', expect.objectContaining({ parseResponse: expect.any(Function) }));
    expect(apiRequest).toHaveBeenNthCalledWith(2, '/api/bff/dashboards/manager?period=QUARTERLY', expect.objectContaining({ parseResponse: expect.any(Function) }));
    expect(apiRequest).toHaveBeenNthCalledWith(3, '/api/bff/dashboards/collaborator?period=SEMESTERLY', expect.objectContaining({ parseResponse: expect.any(Function) }));
  });

  it('não envia parâmetros de identidade ou empresa', async () => {
    await getCollaboratorDashboard();
    const path = vi.mocked(apiRequest).mock.calls[0][0];
    expect(path).not.toMatch(/userId|employeeId|companyId/i);
  });

  it('envia a empresa selecionada somente à rota privilegiada do BFF', async () => {
    await getPlatformAdminDashboard({ period: 'QUARTERLY', companyId: 'COMP-9' });
    expect(apiRequest).toHaveBeenCalledWith(
      '/api/bff/dashboards/platform-admin?period=QUARTERLY&companyId=COMP-9',
      expect.objectContaining({ parseResponse: expect.any(Function) }),
    );
  });

  it('consulta opções de filtro pelo BFF e mantém a empresa apenas na rota privilegiada', async () => {
    await getAdminDashboardFilterOptions();
    await getPlatformAdminDashboardFilterOptions('COMP-9');

    expect(apiRequest).toHaveBeenNthCalledWith(1, '/api/bff/dashboards/company-admin/filters',
      expect.objectContaining({ parseResponse: expect.any(Function) }));
    expect(apiRequest).toHaveBeenNthCalledWith(2, '/api/bff/dashboards/platform-admin/filters?companyId=COMP-9',
      expect.objectContaining({ parseResponse: expect.any(Function) }));

    const parser = vi.mocked(apiRequest).mock.calls[0][1]?.parseResponse;
    await expect(parser?.(Response.json({ tools: [{ id: 'TOOL-1', name: 'Ferramenta', provider: 'Fornecedor' }] })))
      .resolves.toEqual({ tools: [{ id: 'TOOL-1', name: 'Ferramenta', provider: 'Fornecedor' }] });
    await expect(parser?.(Response.json({ tools: [{ id: 'TOOL-1' }] })))
      .rejects.toThrow('Não foi possível concluir a operação');
  });

  it('valida os indicadores reais e preserva zero, cobertura e versões da fórmula', () => {
    const parsed = parseDashboardData(validDashboard);
    expect(parsed.period).toBe('QUARTERLY');
    expect(parsed.metrics[0].atual?.valor).toBe(0);
    expect(parsed.metrics[0].atual?.cobertura.total).toBe(0);
    expect(parsed.formulaVersion).toBe('1.0-rc6');
    expect(parseDashboardData({ ...validDashboard, metrics: [{ ...validDashboard.metrics[0], atual: { ...metric, prompt: 'segredo' } }] }).metrics[0].atual)
      .not.toHaveProperty('prompt');
    expect(() => parseDashboardData({ ...validDashboard, metrics: [{ ...validDashboard.metrics[0], metricId: 'MET-99' }] }))
      .toThrow('Não foi possível concluir a operação');
  });
});
