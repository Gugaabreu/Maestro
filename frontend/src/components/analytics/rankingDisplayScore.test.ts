import { expect, it } from 'vitest';
import type { DepartmentRanking } from '../../services/ranking';
import { rankingDisplayScore } from './rankingDisplayScore';

const ranking = (scores: Array<number | null>): DepartmentRanking => ({
  formulaVersion: 'v1', periodo: { inicioInclusivo: '2026-10-01', fimExclusivo: '2026-11-01' },
  pesos: { met03: 3, met04: 3, met09: 3, configurado: true }, metricas: [], quantidadePosicoes: 5,
  colaboradores: scores.map((score, index) => ({
    funcionarioId: String(index), nome: null, posicao: index + 1, dentroDoTop: true,
    pontuacaoFinal: score, estadoDados: score === null ? 'INELEGIVEL_DADOS_INSUFICIENTES' : 'ELEGIVEL',
    metricasInconclusivas: [],
  })),
});

it('converte pontuações positivas e negativas na mesma escala relativa', () => {
  const data = ranking([-1, 0, 1]);
  expect(rankingDisplayScore(data, -1)).toBe(0);
  expect(rankingDisplayScore(data, 0)).toBe(50);
  expect(rankingDisplayScore(data, 1)).toBe(100);
});

it('não transforma empates ou ausência em notas artificiais', () => {
  const data = ranking([0.94, 0.94, null]);
  expect(rankingDisplayScore(data, 0.94)).toBeNull();
  expect(rankingDisplayScore(data, null)).toBeNull();
});
