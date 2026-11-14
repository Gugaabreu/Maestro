import { describe, expect, it } from 'vitest';
import type { TaskOutcomeRow } from '../../services/taskOutcomes';
import { compareTaskOutcomes } from './taskOutcomeComparison';

const row = (overrides: Partial<TaskOutcomeRow>): TaskOutcomeRow => ({
  colaboradorId: 'E1', colaboradorNome: 'Ana', departamentoId: 'D1',
  tipoTarefa: 'RELATORIO', complexidade: 'SIMPLES', comIa: false,
  origem: 'DEMONSTRACAO_SINTETICA', tarefas: 1, aprovadas: 1,
  minutosTotais: 40, minutosPorAprovada: 40, tokensPorAprovada: null,
  ...overrides,
});

describe('comparação de entregas', () => {
  it('inclui tempo de tarefas não aprovadas e exclui pessoas sem os dois grupos', () => {
    const result = compareTaskOutcomes([
      row({ tarefas: 2, aprovadas: 1, minutosTotais: 80, minutosPorAprovada: 30 }),
      row({ comIa: true, minutosTotais: 40, tokensPorAprovada: 120 }),
      row({ colaboradorId: 'E2', comIa: true, minutosTotais: 20 }),
    ]);
    expect(result.pairCount).toBe(1);
    expect(result.excludedTasks).toBe(1);
    expect(result.without.minutesPerApproved).toBe(80);
    expect(result.withAi.minutesPerApproved).toBe(40);
    expect(result.variationPercent).toBe(-50);
  });

  it('não compara origens distintas nem grupos sem aprovações', () => {
    expect(compareTaskOutcomes([
      row({}), row({ comIa: true, origem: 'INTEGRACAO' }),
    ]).variationPercent).toBeNull();
    expect(compareTaskOutcomes([
      row({}), row({ comIa: true, aprovadas: 0, minutosPorAprovada: null }),
    ]).variationPercent).toBeNull();
  });
});
