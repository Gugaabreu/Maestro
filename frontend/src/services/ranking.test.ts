import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getManagerRanking, getRankingWeights, parseRankingData } from './ranking';

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return { ...original, apiRequest: vi.fn() };
});

const validRanking = {
  formulaVersion: 'ranking-v2-zscore-1',
  periodo: { inicioInclusivo: '2026-08-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
  pesos: { met03: 2, met04: 5, met09: 3, configurado: true },
  metricas: [
    { metricId: 'MET-03', unidade: 'TOKENS_POR_CHAMADA', direcao: 'MENOR_MELHOR' },
    { metricId: 'MET-04', unidade: 'PERCENTUAL', direcao: 'MAIOR_MELHOR' },
    { metricId: 'MET-09', unidade: 'PERCENTUAL', direcao: 'MENOR_MELHOR' },
  ],
  quantidadePosicoes: 1,
  colaboradores: [
    { funcionarioId: 'F-1', nome: 'Ana', posicao: 1, dentroDoTop: true, pontuacaoFinal: 0, estadoDados: 'ELEGIVEL', metricasInconclusivas: [] },
    { funcionarioId: 'F-2', nome: null, posicao: null, dentroDoTop: false, pontuacaoFinal: null, estadoDados: 'INELEGIVEL_DADOS_INSUFICIENTES', metricasInconclusivas: ['MET-09'] },
  ],
};

describe('serviço de ranking via BFF', () => {
  beforeEach(() => vi.clearAllMocks());

  it('envia somente o período ao ranking do gestor e instala o validador de contrato', async () => {
    await getManagerRanking('QUARTERLY');
    expect(apiRequest).toHaveBeenCalledWith(
      '/api/bff/ranking/manager?period=QUARTERLY',
      expect.objectContaining({ parseResponse: expect.any(Function) }),
    );
  });

  it('valida o ranking e remove campos que não pertencem ao contrato público', () => {
    const parsed = parseRankingData({ ...validRanking, prompt: 'não deve chegar à tela' });
    expect(parsed.colaboradores).toHaveLength(2);
    expect(parsed).not.toHaveProperty('prompt');
    expect(parsed.colaboradores[0].pontuacaoFinal).toBe(0);
  });

  it('rejeita métricas ausentes, direção inválida e colaborador inconsistente', () => {
    expect(() => parseRankingData({ ...validRanking, metricas: [] })).toThrow('Não foi possível concluir a operação');
    expect(() => parseRankingData({
      ...validRanking,
      metricas: validRanking.metricas.map((metric) => metric.metricId === 'MET-04' ? { ...metric, direcao: 'QUALQUER' } : metric),
    })).toThrow('Não foi possível concluir a operação');
    expect(() => parseRankingData({
      ...validRanking,
      colaboradores: [{ ...validRanking.colaboradores[1], estadoDados: 'ELEGIVEL' }],
    })).toThrow('Não foi possível concluir a operação');
  });

  it('também valida o contrato retornado pela configuração de pesos', async () => {
    await getRankingWeights();
    expect(apiRequest).toHaveBeenCalledWith(
      '/api/bff/ranking/company-admin/weights',
      expect.objectContaining({ parseResponse: expect.any(Function) }),
    );
  });
});
