import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '../store/authStore';
import { ApiError } from './api';
import { getManagerDashboard } from './dashboards';
import { dashboardApiResponse } from '../test/fixtures/dashboard';

describe('integração HTTP dos dashboards', () => {
  const fetchMock = vi.fn();
  beforeEach(() => {
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
    useAuthStore.setState({ token: 'access-token', user: null, initialized: true });
  });
  afterEach(() => vi.unstubAllGlobals());

  it('consulta o BFF com bearer, período e sem empresa ou identidade enviados pelo navegador', async () => {
    fetchMock.mockResolvedValue(Response.json({ ...dashboardApiResponse(), period: 'QUARTERLY' }));
    const controller = new AbortController();
    const result = await getManagerDashboard({ period: 'QUARTERLY' }, controller.signal);
    expect(result.period).toBe('QUARTERLY');

    const [path, options] = fetchMock.mock.calls[0] as [string, RequestInit];
    const url = new URL(path, 'http://localhost');
    const headers = options.headers as Headers;
    expect(url.pathname).toBe('/api/bff/dashboards/manager');
    expect(url.searchParams.get('period')).toBe('QUARTERLY');
    expect(url.search).not.toMatch(/companyId|employeeId|userId/i);
    expect(headers.get('Authorization')).toBe('Bearer access-token');
    expect(options.signal).toBe(controller.signal);
  });

  it('rejeita resposta de sucesso incompatível com o contrato', async () => {
    fetchMock.mockResolvedValue(Response.json({ ...dashboardApiResponse(), metrics: [{ metricId: 'MET-99' }] }));
    await expect(getManagerDashboard({ period: 'QUARTERLY' })).rejects.toMatchObject({
      name: 'ApiError', status: 502, message: 'Não foi possível concluir a operação. Tente novamente.',
    } satisfies Partial<ApiError>);
  });

  it('preserva a negação 403 para a interface limpar o painel sem expor dados anteriores', async () => {
    fetchMock.mockResolvedValue(Response.json({ message: 'Acesso negado.' }, { status: 403 }));
    await expect(getManagerDashboard({ period: 'QUARTERLY' })).rejects.toMatchObject({
      name: 'ApiError', status: 403, message: 'Você não tem permissão para realizar esta ação.',
    } satisfies Partial<ApiError>);
  });
});
