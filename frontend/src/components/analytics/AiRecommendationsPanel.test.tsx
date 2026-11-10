import { render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { getAiRecommendations } from '../../services/aiRecommendations';
import { AiRecommendationsPanel } from './AiRecommendationsPanel';

vi.mock('../../services/aiRecommendations', () => ({ getAiRecommendations: vi.fn() }));

it('preserva uma revisão FinOps quando não há sugestões personalizadas', async () => {
  vi.mocked(getAiRecommendations).mockResolvedValueOnce({
    company_id: 'C01', period: '2026-07-01', estado_ml: 'INDISPONIVEL', estado_finops: 'CONCLUSIVO',
    acoes: [{
      origem: 'DETERMINISTICA', regra_id: 'REVISAR_FATURAMENTO_SEM_MODELO', regra_versao: 'sui315-piloto-1.0.0',
      prioridade: 1, profile_id: null, model_version: null, acao: 'Revisar a atribuição das faturas',
      justificativa: 'A MET-08 indica custo sem modelo.', limitacao: 'Não é estimativa de economia.',
      evidencias: [{ chave: 'MET-08', fonte: 'ai_billing', valor: 98.65, unidade: 'PERCENTUAL_CUSTO_SEM_MODELO',
        versao: '1.0-rc7', cobertura: { total: 288, comDadosObrigatorios: 288, percentual: 100, completa: true, observacao: 'USD' } }],
    }],
  });
  render(<AiRecommendationsPanel mode="company-admin" companyId="C01" month="2026-07" />);
  expect(await screen.findByText('Revisão FinOps por regra')).toBeInTheDocument();
  expect(screen.getByText(/Sugestões personalizadas indisponíveis/)).toBeInTheDocument();
  expect(getAiRecommendations).toHaveBeenCalledWith('company-admin', 'C01', '2026-07', expect.any(AbortSignal));
});
