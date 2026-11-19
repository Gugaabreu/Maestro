import { render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { apiRequest } from '../../services/api';
import { useAuthStore } from '../../store/authStore';
import { useCollaboratorFilters } from '../../store/collaboratorFilters';
import { CollaboratorUsageProfile } from './CollaboratorUsageProfile';

vi.mock('../../services/api', () => ({ apiRequest: vi.fn() }));

const request = vi.mocked(apiRequest);
const profile = {
  model_version: 'sui376-kmeans-1.0.0',
  profile_status: 'ELIGIBLE',
  profile_id: 'P01',
  profile_name: 'Mais tokens por requisição',
  tokens_per_request_3m: 1492,
  distinct_tools_3m: 3,
  success_rate_3m: 0.961,
};

beforeEach(() => {
  vi.setSystemTime(new Date('2026-11-15T12:00:00Z'));
  useCollaboratorFilters.setState({ scope: 'C01:C01-E0012', referenceMonth: '2026-07', months: 2 });
  useAuthStore.setState({
    token: 'test',
    initialized: true,
    user: { id: 'C01-E0012', name: 'Colaborador de teste', role: 'COLLABORATOR', company: { id: 'C01', name: 'Empresa teste' } },
  });
  request.mockReset();
});

afterEach(() => vi.useRealTimers());

it('alinha os dados ao mês publicado e mantém as métricas da nova janela quando falta classificação', async () => {
  request.mockImplementation(async (path) => {
    const url = new URL(path, 'http://localhost');
    const period = url.searchParams.get('period') ?? '2026-07-01';
    if (url.pathname.endsWith('/ai-profiles')) {
      return {
        period,
        resultado: period === '2026-06-01' ? { profile_status: 'INSUFFICIENT_HISTORY', profile_name: null } : profile,
      };
    }
    if (url.pathname.endsWith('/ai-recommendations')) return { period, estado_ml: 'SEM_ACAO_ELEGIVEL', acoes: [] };
    if (url.pathname.endsWith('/metricas/meu-uso')) {
      return { metricas: [{ metricId: 'MET-03', status: 'CONCLUSIVO', valor: 713 }] };
    }
    if (url.pathname.endsWith('/api/v1/me')) {
      return { nomeCompleto: 'Colaborador de teste', empresaId: 'C01', empresaNome: 'Empresa teste' };
    }
    return [];
  });

  render(<MemoryRouter initialEntries={['/colaborador/perfil-de-uso']}><CollaboratorUsageProfile /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Uso intensivo e focado' })).toBeInTheDocument();
  expect(screen.getByText(/Mês final: 2026-07/)).toBeInTheDocument();
  expect(request).toHaveBeenCalledWith(
    '/api/v1/empresas/C01/metricas/meu-uso?inicio=2026-05-01T00%3A00%3A00&fim=2026-08-01T00%3A00%3A00',
    expect.anything(),
  );
  expect(request).toHaveBeenCalledWith(
    '/api/v1/empresas/C01/meu-uso/tokens-por-hora?inicio=2026-05&fim=2026-07',
    expect.anything(),
  );

  useCollaboratorFilters.getState().setReferenceMonth('2026-06');

  expect(await screen.findByText('Ainda não há três meses completos de histórico para esta janela.')).toBeInTheDocument();
  expect(screen.queryByText('Mais tokens por requisição')).not.toBeInTheDocument();
  expect(screen.getByText('713')).toBeInTheDocument();
  expect(request).toHaveBeenCalledWith(
    '/api/v1/empresas/C01/metricas/meu-uso?inicio=2026-04-01T00%3A00%3A00&fim=2026-07-01T00%3A00%3A00',
    expect.anything(),
  );
  expect(request).toHaveBeenCalledWith(
    '/api/v1/empresas/C01/meu-uso/ferramentas-modelos?inicio=2026-04&fim=2026-06',
    expect.anything(),
  );
  await waitFor(() => expect(request).toHaveBeenCalledWith(
    '/api/bff/dashboards/collaborator/ai-recommendations?period=2026-06-01',
    expect.anything(),
  ));
});
