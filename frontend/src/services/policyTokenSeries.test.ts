import { describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getPolicyTokenSeries } from './policyTokenSeries';

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return { ...original, apiRequest: vi.fn() };
});

describe('série de tokens fora da política', () => {
  it('envia período e filtros, preservando zero e classificação parcial', async () => {
    await getPolicyTokenSeries('EMP-1', '2026-05', '2026-06', 'DEP-1', 'TOOL-1');
    const [path, options] = vi.mocked(apiRequest).mock.calls[0];
    expect(path).toBe('/api/v1/empresas/EMP-1/tokens-fora-politica?inicio=2026-05&fim=2026-06&departamentoId=DEP-1&ferramentaId=TOOL-1');
    const result = await options?.parseResponse?.(Response.json([
      { mes: '2026-05', tokensForaPolitica: 0, chamadas: 5, chamadasForaPolitica: 0, classificacaoCompleta: true },
      { mes: '2026-06', tokensForaPolitica: null, chamadas: 2, chamadasForaPolitica: 2, classificacaoCompleta: false },
    ]));
    expect(result).toEqual([
      { mes: '2026-05', tokensForaPolitica: 0, chamadas: 5, chamadasForaPolitica: 0, classificacaoCompleta: true },
      { mes: '2026-06', tokensForaPolitica: null, chamadas: 2, chamadasForaPolitica: 2, classificacaoCompleta: false },
    ]);
  });
});
