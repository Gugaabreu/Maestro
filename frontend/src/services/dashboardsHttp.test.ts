import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../store/authStore';
import { ApiError } from './api';
import { getManagerDashboard } from './dashboards';

const dashboard = {
  period: 'QUARTERLY',
  currentPeriod: { label: 'Atual', from: '2026-07-01', to: '2026-09-30' },
  previousPeriod: { label: 'Anterior', from: '2026-04-01', to: '2026-06-30' },
  metrics: {
    aiCalls: { value: 120, previousValue: 100, status: 'AVAILABLE', coveragePercent: 100 },
    tokensPerCall: { value: 420, previousValue: 440, status: 'AVAILABLE', coveragePercent: 98 },
    successRate: { value: 97.5, previousValue: 96, status: 'AVAILABLE', coveragePercent: 100 },
  },
};

describe('integração HTTP dos dashboards', () => {
  const fetchMock = vi.fn();

  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    useAuthStore.setState({ token: 'access-token', user: null, initialized: true });
  });

  afterEach(() => vi.unstubAllGlobals());

  it('consulta a rota do gestor com bearer token, período e sem filtros de escopo', async () => {
    fetchMock.mockResolvedValue(Response.json(dashboard));
    const controller = new AbortController();

    await expect(getManagerDashboard({ period: 'QUARTERLY' }, controller.signal)).resolves.toEqual(dashboard);

    const [path, options] = fetchMock.mock.calls[0] as [string, RequestInit];
    const url = new URL(path, 'http://localhost');
    const headers = options.headers as Headers;
    expect(url.pathname).toBe('/api/bff/dashboards/manager');
    expect(url.searchParams.get('period')).toBe('QUARTERLY');
    expect(url.search).not.toMatch(/companyId|departmentId|employeeId|userId/i);
    expect(headers.get('Authorization')).toBe('Bearer access-token');
    expect(headers.get('X-Trace-Id')).toBeTruthy();
    expect(options.signal).toBe(controller.signal);
  });

  it('rejeita uma resposta HTTP bem-sucedida que viole o contrato do dashboard', async () => {
    fetchMock.mockResolvedValue(Response.json({ ...dashboard, metrics: { aiCalls: dashboard.metrics.aiCalls } }));

    await expect(getManagerDashboard({ period: 'QUARTERLY' })).rejects.toMatchObject({
      name: 'ApiError', status: 502, message: 'A API retornou um contrato de dashboard inválido.',
    } satisfies Partial<ApiError>);
  });

  it('preserva a negação 403 para que a interface limpe o painel sem expor dados', async () => {
    fetchMock.mockResolvedValue(Response.json({ message: 'Acesso negado.' }, { status: 403 }));

    await expect(getManagerDashboard({ period: 'QUARTERLY' })).rejects.toMatchObject({
      name: 'ApiError', status: 403, message: 'Acesso negado.',
    } satisfies Partial<ApiError>);
  });
});
