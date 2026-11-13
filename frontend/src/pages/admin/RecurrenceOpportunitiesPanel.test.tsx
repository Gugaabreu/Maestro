import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { getRecurrenceOpportunity, listRecurrenceOpportunities, type RecurrenceList } from '../../services/recurrenceOpportunities';
import { RecurrenceOpportunitiesPanel } from './RecurrenceOpportunitiesPanel';

vi.mock('../../services/recurrenceOpportunities', () => ({
  getRecurrenceOpportunity: vi.fn(),
  listRecurrenceOpportunities: vi.fn(),
}));

const scope = {
  empresaId: 'C01', fonte: 'AI_USAGE_LOGS' as const, versaoRegra: 'recorrencia-contexto-v1', minimoChamadas: 10,
  periodo: { inicioInclusivo: '2026-07-01T00:00:00Z', fimExclusivo: '2026-08-01T00:00:00Z' },
  cobertura: { chamadasElegiveis: 20, chamadasContextualizadas: 12 },
};
const opportunity = { contextoId: 'a'.repeat(64), titulo: 'Contexto recorrente de uso de IA', chamadas: 12 };
const available: RecurrenceList = { ...scope, estado: 'OPORTUNIDADE_DISPONIVEL', oportunidades: [opportunity] };

beforeEach(() => vi.resetAllMocks());

it('busca o mês escolhido somente após a abertura e exibe evidência e ação para o mesmo contexto', async () => {
  vi.mocked(listRecurrenceOpportunities).mockResolvedValue(available);
  vi.mocked(getRecurrenceOpportunity).mockResolvedValue({
    ...scope,
    oportunidade: {
      ...opportunity,
      evidencias: { registrosConsolidados: 4 },
      justificativa: 'O contexto reuniu 12 chamadas elegíveis.',
      proposta: { tipo: 'SKILL_CORPORATIVA', acao: 'Confirme com a equipe se as chamadas atendem à mesma tarefa.' },
      limitacoes: ['A contagem mede frequência de uso.'],
    },
  });

  render(<RecurrenceOpportunitiesPanel />);
  expect(listRecurrenceOpportunities).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Consultar recorrências' }));
  fireEvent.change(screen.getByLabelText('Mês do histórico (UTC)'), { target: { value: '2026-07' } });

  const item = await screen.findByRole('button', { name: /12 chamadas/ });
  expect(listRecurrenceOpportunities).toHaveBeenLastCalledWith('2026-07', expect.any(AbortSignal));
  expect(screen.getByText('12 de 20')).toBeInTheDocument();
  fireEvent.click(item);

  expect(await screen.findByText('4 registros consolidados')).toBeInTheDocument();
  expect(getRecurrenceOpportunity).toHaveBeenCalledWith('2026-07', opportunity.contextoId, expect.any(AbortSignal));
  expect(screen.getByText('Confirme com a equipe se as chamadas atendem à mesma tarefa.')).toBeInTheDocument();
  expect(screen.queryByText('SKILL_CORPORATIVA')).not.toBeInTheDocument();
});

it.each([
  ['DADOS_INSUFICIENTES', /Dados insuficientes/, 9],
  ['NENHUMA_OPORTUNIDADE', /Nenhum contexto chegou/, 12],
] as const)('distingue %s sem apresentar ação', async (estado, message, contextualized) => {
  vi.mocked(listRecurrenceOpportunities).mockResolvedValue({
    ...scope, estado, oportunidades: [],
    cobertura: { ...scope.cobertura, chamadasContextualizadas: contextualized },
  });
  render(<RecurrenceOpportunitiesPanel />);
  fireEvent.click(screen.getByRole('button', { name: 'Consultar recorrências' }));
  expect(await screen.findByText(message)).toBeInTheDocument();
  expect(screen.queryByText('Próximo passo com a equipe')).not.toBeInTheDocument();
});
