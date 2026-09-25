import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as apiModule from './api';
import { getAlert, listAlerts, resolveAlert, type FinOpsAlert } from './alerts';

const alert: FinOpsAlert = {
  id: '76ce9f80-319a-4d55-8a42-5cb78a4adfd8',
  periodo: '2026-09',
  categoria: 'ORCAMENTO',
  severidade: 'AVISO',
  status: 'ATIVO',
  titulo: 'Orçamento próximo do limite',
  causa: 'O consumo atingiu 95% do orçamento.',
  evidencias: [{ chave: 'percentualConsumido', rotulo: 'Percentual consumido', valor: '95.00', unidade: '%' }],
  acaoRecomendada: 'Revisar o consumo previsto.',
  referenciaOrigem: 'budget:2026-09',
  criadoEm: '2026-09-15T15:00:00Z',
  atualizadoEm: '2026-09-15T15:00:00Z',
  resolvidoEm: null,
};

describe('serviço de alertas FinOps', () => {
  beforeEach(() => vi.restoreAllMocks());

  it('lista alertas com filtros do contrato e sem enviar o tenant', async () => {
    const request = vi.spyOn(apiModule, 'apiRequest').mockResolvedValue({
      itens: [alert], pagina: 2, tamanho: 10, totalElementos: 21n, totalPaginas: 3,
      totaisPorStatus: { ativos: 20n, resolvidos: 1n },
    });

    await listAlerts({
      status: 'ATIVO', categorias: ['ORCAMENTO', 'LICENCA'], severidades: ['CRITICO'],
      periodoInicio: '2026-08', periodoFim: '2026-09', pagina: 2, tamanho: 10,
    });

    const [path, options] = request.mock.calls[0];
    const url = new URL(path, 'http://localhost');
    expect(url.pathname).toBe('/api/v1/finops/alertas');
    expect(Object.fromEntries(url.searchParams)).toEqual({
      pagina: '2', tamanho: '10', status: 'ATIVO', categorias: 'ORCAMENTO,LICENCA',
      severidades: 'CRITICO', periodoInicio: '2026-08', periodoFim: '2026-09',
    });
    expect(path).not.toMatch(/tenant|empresa/i);
    expect(options).toMatchObject({ method: 'GET' });
  });

  it('consulta o detalhe codificando o identificador na URL', async () => {
    const request = vi.spyOn(apiModule, 'apiRequest').mockResolvedValue(alert);

    await getAlert('alerta/externo');

    expect(request).toHaveBeenCalledWith('/api/v1/finops/alertas/alerta%2Fexterno', expect.objectContaining({
      method: 'GET',
    }));
  });

  it('resolve o alerta com PATCH sem corpo', async () => {
    const resolved = { ...alert, status: 'RESOLVIDO' as const, resolvidoEm: '2026-09-16T10:00:00Z' };
    const request = vi.spyOn(apiModule, 'apiRequest').mockResolvedValue(resolved);

    await expect(resolveAlert(alert.id)).resolves.toEqual(resolved);

    expect(request).toHaveBeenCalledWith(
      `/api/v1/finops/alertas/${alert.id}/resolucao`,
      expect.not.objectContaining({ body: expect.anything() }),
    );
    expect(request.mock.calls[0][1]).toMatchObject({ method: 'PATCH' });
  });

  it('rejeita respostas que violem o contrato', async () => {
    vi.spyOn(apiModule, 'apiRequest').mockResolvedValue({
      ...alert, status: 'RESOLVIDO', resolvidoEm: null,
    });

    await expect(getAlert(alert.id)).rejects.toBeInstanceOf(apiModule.ApiError);
  });

  it('aceita ação recomendada ausente e preserva a evidência como texto', async () => {
    const response = { ...alert, acaoRecomendada: null, evidencias: [
      { chave: 'ultimaFatura', rotulo: 'Última fatura', valor: 'Não identificada', unidade: null },
    ] };
    vi.spyOn(apiModule, 'apiRequest').mockResolvedValue(response);

    await expect(getAlert(alert.id)).resolves.toEqual(response);
  });
});
