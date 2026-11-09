import { describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getAdoptionHistory } from './adoptionHistory';

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return { ...original, apiRequest: vi.fn() };
});

describe('histórico de adoção', () => {
  it('consulta o período e preserva indisponibilidade sem criar percentuais', async () => {
    await getAdoptionHistory('EMP-1', '2026-10', 6, 'DEP-1', 'TOOL-1');
    const [path, options] = vi.mocked(apiRequest).mock.calls[0];
    expect(path).toBe('/api/v1/empresas/EMP-1/adocao-departamentos/historico?fim=2026-10&meses=6&departamentoId=DEP-1&ferramentaId=TOOL-1');
    const value = { historicoDisponivel: false, inicioHistoricoConfiavel: '2026-11-07T12:00:00',
      inicioAnterior: '2025-11-01T00:00:00', inicioAtual: '2026-05-01T00:00:00',
      fimAtual: '2026-11-01T00:00:00', departamentos: [] };
    await expect(options?.parseResponse?.(Response.json(value))).resolves.toEqual(value);
  });
});
