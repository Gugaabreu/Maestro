import { render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { apiRequest } from '../../services/api';
import { useAuthStore } from '../../store/authStore';
import { useCollaboratorFilters } from '../../store/collaboratorFilters';
import { CollaboratorUsageProfile } from './CollaboratorUsageProfile';

vi.mock('../../services/api', () => ({ apiRequest: vi.fn() }));

const request = vi.mocked(apiRequest);
const eixos = (profile_id: string, profile_name: string, tokens: number, days: number,
  boundaries: { tokens?: number; days?: number } = {}) => ({
  model_version: 'sui376-eixos-2.0.0',
  profile_status: 'ELIGIBLE',
  usage_evidence_band: 'FIVE_OR_MORE_REQUESTS',
  profile_id,
  profile_name,
  tokens_per_request_3m: tokens,
  distinct_tools_3m: null,
  success_rate_3m: null,
  active_days_3m: days,
  tokens_per_request_3m_boundary: boundaries.tokens ?? null,
  active_days_3m_boundary: boundaries.days ?? null,
});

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

function render_() {
  return render(<MemoryRouter initialEntries={['/colaborador/perfil-de-uso']}><CollaboratorUsageProfile /></MemoryRouter>);
}

it('alinha os dados ao mês publicado e mostra o palco de afinação quando falta classificação', async () => {
  request.mockImplementation(async (path) => {
    const url = new URL(path, 'http://localhost');
    const period = url.searchParams.get('period') ?? '2026-07-01';
    if (url.pathname.endsWith('/ai-profiles')) {
      return {
        period,
        resultado: period === '2026-06-01'
          ? { profile_status: 'INSUFFICIENT_HISTORY', profile_name: null }
          : eixos('BL', 'pedidos mais curtos; uso concentrado em menos dias', 505, 21),
      };
    }
    if (url.pathname.endsWith('/perfil-uso/guia')) return {
      period, profile_status: 'PUBLICADO', profile_id: 'BL', profile_name: 'pedidos mais curtos; uso concentrado em menos dias',
      model_version: 'sui376-eixos-2.0.0',
      previous_profile_id: null, comparison_status: 'SEM_COMPARACAO', suggestions: [],
    };
    if (url.pathname.endsWith('/metricas/meu-uso')) {
      return { metricas: [{ metricId: 'MET-04', status: 'CONCLUSIVO', valor: 96.1, cobertura: { completa: true } }] };
    }
    if (url.pathname.endsWith('/api/v1/me')) {
      return { nomeCompleto: 'Colaborador de teste', empresaId: 'C01', empresaNome: 'Empresa teste' };
    }
    return [];
  });

  render_();
  expect(await screen.findByRole('heading', { name: 'Breve e Livre' })).toBeInTheDocument();
  expect(screen.getByText('Oi, Colaborador! Seu perfil de uso é…')).toBeInTheDocument();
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

  expect(await screen.findByRole('heading', { name: 'quase lá no palco' })).toBeInTheDocument();
  expect(screen.getByText('Ainda não há três meses completos de histórico para esta janela.')).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Flauta' })).not.toBeInTheDocument();
  const lineup = screen.getByRole('heading', { name: 'Quem está afinando com você' }).closest('section')!;
  for (const name of ['Violoncelo', 'Harpa', 'Violino', 'Flauta']) expect(within(lineup).getByText(name)).toBeInTheDocument();
  expect(screen.getByText('96,1%')).toBeInTheDocument();
  expect(request).toHaveBeenCalledWith(
    '/api/v1/empresas/C01/meu-uso/ferramentas-modelos?inicio=2026-04&fim=2026-06',
    expect.anything(),
  );
  await waitFor(() => expect(request).toHaveBeenCalledWith(
    '/api/v1/empresas/C01/perfil-uso/guia?period=2026-06-01',
    expect.anything(),
  ));
});

it('apresenta o instrumento, os dois eixos, o ritmo, a orquestra e os vizinhos do perfil', async () => {
  request.mockImplementation(async (path) => {
    const url = new URL(path, 'http://localhost');
    const period = url.searchParams.get('period') ?? '2026-07-01';
    if (url.pathname.endsWith('/ai-profiles')) {
      return { period, resultado: eixos('BR', 'pedidos mais curtos; uso distribuído em mais dias', 470, 63, { tokens: 600, days: 40 }) };
    }
    if (url.pathname.endsWith('/perfil-uso/guia')) return {
      period, profile_status: 'PUBLICADO', profile_id: 'BR', profile_name: 'pedidos mais curtos; uso distribuído em mais dias',
      model_version: 'sui376-eixos-2.0.0',
      previous_profile_id: 'BL', comparison_status: 'PERFIL_ALTERADO', suggestions: [],
    };
    if (url.pathname.endsWith('/metricas/meu-uso')) return { metricas: [] };
    if (url.pathname.endsWith('/api/v1/me')) return { nomeCompleto: 'Colaborador de teste', empresaId: 'C01', empresaNome: 'Empresa teste' };
    if (url.pathname.endsWith('/meu-uso/ferramentas-modelos')) {
      return [
        { ferramentaId: 'T1', ferramentaNome: 'Assistente', modeloId: 'M1', modeloNome: 'A', chamadas: 75, tokens: 10, chamadasComTokens: 75 },
        { ferramentaId: 'T2', ferramentaNome: 'Chat', modeloId: 'M2', modeloNome: 'B', chamadas: 25, tokens: 10, chamadasComTokens: 25 },
      ];
    }
    if (url.pathname.endsWith('/meu-uso/tokens-por-hora')) {
      return [
        { dia: '2026-07-31', hora: 10, tokens: 900, registrosSemTokens: 0 },
        { dia: '2026-07-20', hora: 9, tokens: 300, registrosSemTokens: 0 },
        { dia: '2026-06-01', hora: 9, tokens: 300, registrosSemTokens: 0 },
      ];
    }
    return [];
  });

  const { container } = render_();
  expect(await screen.findByRole('heading', { name: 'Breve e Ritmado' })).toBeInTheDocument();
  const profileCard = container.querySelector<HTMLElement>('.maestro-flame-card')!;
  expect(within(profileCard).getByText('Violino')).toBeInTheDocument();
  expect(screen.queryByRole('heading', { name: 'Violino' })).not.toBeInTheDocument();
  expect(container.querySelector('.usage-dossier')).toHaveAttribute('data-profile', 'BR');
  expect(screen.getByText('#DiretoAoPonto')).toBeInTheDocument();
  expect(screen.getByText('B-R')).toBeInTheDocument();
  expect(screen.getByRole('img', { name: /^Seu lado: Breve \(B\)\. Fronteira na sua empresa: 600 tokens\. Você está 22% abaixo\.$/ }))
    .toBeInTheDocument();
  expect(screen.getByRole('img', { name: /^Seu lado: \(R\) Ritmado\. Fronteira na sua empresa: 40 dias\. Você está 23 dias acima\.$/ }))
    .toBeInTheDocument();
  expect(container.querySelectorAll('.maestro-boundary')).toHaveLength(2);
  expect(screen.getByText('470 tokens por pedido, em média')).toBeInTheDocument();
  expect(screen.getByText('63 dias com uso nos três meses da janela')).toBeInTheDocument();
  // Só os dias dentro dos últimos 30 dias da janela (até 31/07) entram no ritmo.
  expect(screen.getByText('2 dias com uso · 28 de pausa')).toBeInTheDocument();
  expect(screen.getByRole('heading', { name: 'Sua orquestra · 2 ferramentas' })).toBeInTheDocument();
  expect(screen.getByText('Ferramenta solista').nextSibling).toHaveTextContent('Assistente');
  expect(screen.getByText(/Arcadas curtas e precisas/)).toBeInTheDocument();
  const duets = screen.getByRole('heading', { name: 'Duetos naturais' }).closest('section')!;
  expect(within(duets).getByText('Violoncelo')).toBeInTheDocument();
  expect(within(duets).getByText('Flauta')).toBeInTheDocument();
  const contrast = screen.getByRole('heading', { name: 'Timbre contrastante' }).closest('section')!;
  expect(within(contrast).getByText('Harpa')).toBeInTheDocument();
  expect(screen.getByText(/compara seu uso com o das pessoas da sua empresa/)).toBeInTheDocument();
});
