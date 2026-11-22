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

it('rotula as evidências da geração por eixos com nomes legíveis', async () => {
  const versao = 'sui376-eixos-2.0.0';
  const evidencia = (chave: string, valor: number | string, unidade: string | null) =>
    ({ chave, fonte: 'SUI-377', valor, unidade, versao, cobertura: null });
  vi.mocked(getAiRecommendations).mockResolvedValueOnce({
    company_id: 'C01', period: '2026-07-01', estado_ml: 'DISPONIVEL',
    acoes: [{
      origem: 'ML', regra_id: 'REVISAR_USO_PROPRIO', regra_versao: 'sui315-piloto-1.0.1', prioridade: 1,
      profile_id: 'BL', model_version: versao, acao: 'Revisar seus hábitos de uso de IA',
      justificativa: 'Use os indicadores da janela.', limitacao: 'Demonstração sintética.',
      evidencias: [evidencia('active_days_3m', 21, 'DIAS'), evidencia('profile_share_BL', 0.4, 'PROPORCAO')],
    }],
  });
  render(<AiRecommendationsPanel mode="collaborator" companyId="C01" month="2026-07" />);
  expect(await screen.findByText(/Dias com uso de IA: 21 dias/)).toBeInTheDocument();
  expect(screen.getByText(/Participação do perfil Flauta: 40%/)).toBeInTheDocument();
});
