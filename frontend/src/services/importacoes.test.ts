import { beforeEach, describe, expect, it, vi } from 'vitest';
import { apiRequest } from './api';
import { getImportBatch, getImportPreview, getImportReport, listImportAttempts } from './importacoes';

vi.mock('./api', () => ({ apiRequest: vi.fn() }));

describe('serviço de importações', () => {
  beforeEach(() => vi.clearAllMocks());

  it('sempre envia o tenant e a paginação nas consultas', () => {
    listImportAttempts('EMPRESA A/1', 2, 50);
    expect(apiRequest).toHaveBeenCalledWith(
      '/api/v1/importacoes/tentativas?empresaId=EMPRESA+A%2F1&pagina=2&tamanho=50',
      { signal: undefined },
    );
  });

  it('consulta relatório, lote e preview somente no escopo informado', () => {
    getImportReport('EMP-1', '2026-09-01T00:00:00Z', '2026-10-01T00:00:00Z');
    getImportBatch('EMP-1', 'LOTE/1');
    getImportPreview('EMP-1', 'LOTE/1');

    expect(apiRequest).toHaveBeenNthCalledWith(1,
      '/api/v1/importacoes/relatorio?empresaId=EMP-1&inicio=2026-09-01T00%3A00%3A00Z&fim=2026-10-01T00%3A00%3A00Z',
      { signal: undefined });
    expect(apiRequest).toHaveBeenNthCalledWith(2,
      '/api/v1/importacoes/LOTE%2F1?empresaId=EMP-1', { signal: undefined });
    expect(apiRequest).toHaveBeenNthCalledWith(3,
      '/api/v1/importacoes/LOTE%2F1/preview?empresaId=EMP-1&pagina=0&tamanho=20',
      { signal: undefined });
  });
});
