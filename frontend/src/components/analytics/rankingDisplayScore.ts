import type { DepartmentRanking } from '../../services/ranking';

export function rankingDisplayScore(ranking: DepartmentRanking, score: number | null): number | null {
  if (score === null || !Number.isFinite(score)) return null;
  const scores = ranking.colaboradores
    .filter((person) => person.estadoDados === 'ELEGIVEL' && person.pontuacaoFinal !== null)
    .map((person) => person.pontuacaoFinal as number);
  if (scores.length === 0) return null;
  const minimum = Math.min(...scores);
  const maximum = Math.max(...scores);
  if (minimum === maximum) return null;
  return Math.round((score - minimum) / (maximum - minimum) * 100);
}
