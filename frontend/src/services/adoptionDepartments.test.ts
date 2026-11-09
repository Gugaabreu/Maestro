import { describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getDepartmentAdoption } from './adoptionDepartments';

vi.mock('./api', async (importOriginal) => {
  const original = await importOriginal<typeof import('./api')>();
  return { ...original, apiRequest: vi.fn() };
});

describe('adoção por departamento', () => {
  it('consulta o escopo autorizado e preserva departamentos sem denominador', async () => {
    await getDepartmentAdoption('EMP-1', '2026-05', '2026-06', '', 'TOOL-1');
    const [path, options] = vi.mocked(apiRequest).mock.calls[0];
    expect(path).toBe('/api/v1/empresas/EMP-1/adocao-departamentos?inicio=2026-05&fim=2026-06&ferramentaId=TOOL-1');
    const result = await options?.parseResponse?.(Response.json([
      { departamentoId: 'DEP-1', departamentoNome: 'Dados', colaboradoresAtivos: 2, colaboradoresComUso: 1, percentual: 50 },
      { departamentoId: 'DEP-2', departamentoNome: 'Financeiro', colaboradoresAtivos: 0, colaboradoresComUso: 0, percentual: null },
    ]));
    expect(result).toHaveLength(2);
    expect((result as { percentual: number | null }[])[1].percentual).toBeNull();
  });
});
