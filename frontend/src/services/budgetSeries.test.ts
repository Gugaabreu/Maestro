import { describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getBudgetSeries } from './budgetSeries';

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return { ...original, apiRequest: vi.fn() };
});

describe('série de orçamento', () => {
  it('preserva zero e mês inconclusivo sem converter ausência em gasto zero', async () => {
    await getBudgetSeries('EMP-1', '2026-05', '2026-06');
    const [path, options] = vi.mocked(apiRequest).mock.calls[0];
    expect(path).toBe('/api/v1/empresas/EMP-1/orcamento-executado?inicio=2026-05&fim=2026-06');
    const result = await options?.parseResponse?.(Response.json([
      { mes: '2026-05', orcadoUsd: 100, executadoUsd: 0, diferencaUsd: 100 },
      { mes: '2026-06', orcadoUsd: null, executadoUsd: 20, diferencaUsd: null },
    ]));
    expect(result).toEqual([
      { mes: '2026-05', orcadoUsd: 100, executadoUsd: 0, diferencaUsd: 100 },
      { mes: '2026-06', orcadoUsd: null, executadoUsd: 20, diferencaUsd: null },
    ]);
  });
});
