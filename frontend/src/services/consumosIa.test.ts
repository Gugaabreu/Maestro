import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import * as apiModule from './api';
import {
  consultarConsumosIa,
  normalizarDataHora,
  validarPeriodoConsulta,
  type PaginaConsumosIa,
} from './consumosIa';

const itemValido = {
  id: 'USAGE-001',
  ocorridoEm: '2026-09-01T10:00:00',
  colaboradorId: 'EMP-001',
  empresaId: 'COMP-001',
  departamentoId: 'DEP-001',
  ferramentaId: 'TOOL-001',
  modeloId: 'MODEL-001',
  aplicacao: 'Editor',
  quantidadeRequisicoes: 1,
  tokensEntrada: 100n,
  tokensSaida: 50n,
  latenciaMs: 200.5,
  status: 'success' as const,
  projetoId: null,
  centroCusto: null,
};

const paginaValida: PaginaConsumosIa = {
  itens: [itemValido],
  pagina: 0,
  tamanho: 20,
  totalElementos: 1n,
  totalPaginas: 1,
};

describe('consultarConsumosIa', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('codifica filtros e aplica a paginação padrão', async () => {
    const request = vi.spyOn(apiModule, 'apiRequest').mockResolvedValue(paginaValida);

    await consultarConsumosIa({
      empresaId: 'COMP/001',
      inicio: '2026-09-01T00:00:00',
      fim: '2026-09-02T00:00:00',
    });

    const [path, options] = request.mock.calls[0];
    const url = new URL(path, 'http://localhost');
    expect(url.pathname).toBe('/api/v1/consumos-ia');
    expect(url.searchParams.get('empresaId')).toBe('COMP/001');
    expect(url.searchParams.get('pagina')).toBe('0');
    expect(url.searchParams.get('tamanho')).toBe('20');
    expect(options).toMatchObject({ method: 'GET' });
  });

  it('preserva valores long acima do limite seguro do JavaScript', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(`{
      "itens": [{
        "id": "USAGE-001",
        "ocorridoEm": "2026-09-01T10:00:00",
        "colaboradorId": "EMP-001",
        "empresaId": "COMP-001",
        "departamentoId": "DEP-001",
        "ferramentaId": "TOOL-001",
        "modeloId": "MODEL-001",
        "aplicacao": "Editor",
        "quantidadeRequisicoes": 1,
        "tokensEntrada": 9223372036854775807,
        "tokensSaida": 9007199254740993,
        "latenciaMs": 200.5,
        "status": "success",
        "projetoId": null,
        "centroCusto": null
      }],
      "pagina": 0,
      "tamanho": 20,
      "totalElementos": 9223372036854775807,
      "totalPaginas": 2147483647
    }`, { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);

    const pagina = await consultarConsumosIa({
      empresaId: 'COMP-001',
      inicio: '2026-09-01T00:00:00',
      fim: '2026-09-02T00:00:00',
    });

    expect(pagina.itens[0].tokensEntrada).toBe(9_223_372_036_854_775_807n);
    expect(pagina.itens[0].tokensSaida).toBe(9_007_199_254_740_993n);
    expect(pagina.totalElementos).toBe(9_223_372_036_854_775_807n);
    expect(pagina.totalPaginas).toBe(2_147_483_647);
  });

  it('rejeita contadores fora do domínio long não negativo', async () => {
    const request = vi.spyOn(apiModule, 'apiRequest');

    for (const tokensEntrada of [-1n, 9_223_372_036_854_775_808n]) {
      request.mockResolvedValueOnce({
        ...paginaValida,
        itens: [{ ...itemValido, tokensEntrada }],
      });

      await expect(consultarConsumosIa({
        empresaId: 'COMP-001',
        inicio: '2026-09-01T00:00:00',
        fim: '2026-09-02T00:00:00',
      })).rejects.toMatchObject({
        message: 'Não foi possível concluir a operação. Tente novamente.',
      });
    }
  });

  it('rejeita uma resposta fora do contrato esperado', async () => {
    vi.spyOn(apiModule, 'apiRequest').mockResolvedValue({ itens: null });

    await expect(consultarConsumosIa({
      empresaId: 'COMP-001',
      inicio: '2026-09-01T00:00:00',
      fim: '2026-09-02T00:00:00',
    })).rejects.toBeInstanceOf(apiModule.ApiError);
  });

  it('rejeita uma data de ocorrência inválida', async () => {
    vi.spyOn(apiModule, 'apiRequest').mockResolvedValue({
      ...paginaValida,
      itens: [{ ...itemValido, ocorridoEm: '2026-02-30T10:00:00' }],
    });

    await expect(consultarConsumosIa({
      empresaId: 'COMP-001',
      inicio: '2026-09-01T00:00:00',
      fim: '2026-09-02T00:00:00',
    })).rejects.toMatchObject({
      message: 'Não foi possível concluir a operação. Tente novamente.',
    });
  });

  it('rejeita o ano zero e aceita os limites válidos do contrato', async () => {
    const request = vi.spyOn(apiModule, 'apiRequest');
    request.mockResolvedValueOnce({
      ...paginaValida,
      itens: [{ ...itemValido, ocorridoEm: '0000-01-01T00:00:00' }],
    });

    await expect(consultarConsumosIa({
      empresaId: 'COMP-001',
      inicio: '2026-09-01T00:00:00',
      fim: '2026-09-02T00:00:00',
    })).rejects.toBeInstanceOf(apiModule.ApiError);

    for (const ocorridoEm of ['0001-01-01T00:00:00', '9999-12-31T23:59:59']) {
      request.mockResolvedValueOnce({
        ...paginaValida,
        itens: [{ ...itemValido, ocorridoEm }],
      });

      await expect(consultarConsumosIa({
        empresaId: 'COMP-001',
        inicio: '2026-09-01T00:00:00',
        fim: '2026-09-02T00:00:00',
      })).resolves.toBeDefined();
    }
  });

  it('valida os limites de requisições e latência', async () => {
    const request = vi.spyOn(apiModule, 'apiRequest');
    request.mockResolvedValueOnce({
      ...paginaValida,
      itens: [{ ...itemValido, quantidadeRequisicoes: 2_147_483_647, latenciaMs: 999_999_999.999 }],
    });

    await expect(consultarConsumosIa({
      empresaId: 'COMP-001',
      inicio: '2026-09-01T00:00:00',
      fim: '2026-09-02T00:00:00',
    })).resolves.toBeDefined();

    for (const item of [
      { ...itemValido, quantidadeRequisicoes: 2_147_483_648 },
      { ...itemValido, latenciaMs: 1_000_000_000 },
      { ...itemValido, latenciaMs: 10.0001 },
    ]) {
      request.mockResolvedValueOnce({ ...paginaValida, itens: [item] });

      await expect(consultarConsumosIa({
        empresaId: 'COMP-001',
        inicio: '2026-09-01T00:00:00',
        fim: '2026-09-02T00:00:00',
      })).rejects.toBeInstanceOf(apiModule.ApiError);
    }
  });

  it('rejeita textos obrigatórios vazios ou acima do limite', async () => {
    const request = vi.spyOn(apiModule, 'apiRequest');

    for (const item of [
      { ...itemValido, empresaId: ' ' },
      { ...itemValido, aplicacao: 'a'.repeat(151) },
      { ...itemValido, aplicacao: 'Unicode inválido\uD800' },
      { ...itemValido, projetoId: '' },
    ]) {
      request.mockResolvedValueOnce({ ...paginaValida, itens: [item] });

      await expect(consultarConsumosIa({
        empresaId: 'COMP-001',
        inicio: '2026-09-01T00:00:00',
        fim: '2026-09-02T00:00:00',
      })).rejects.toBeInstanceOf(apiModule.ApiError);
    }
  });

  it('rejeita totais de paginação inconsistentes', async () => {
    vi.spyOn(apiModule, 'apiRequest').mockResolvedValue({
      itens: [],
      pagina: 0,
      tamanho: 20,
      totalElementos: 0n,
      totalPaginas: 1,
    });

    await expect(consultarConsumosIa({
      empresaId: 'COMP-001',
      inicio: '2026-09-01T00:00:00',
      fim: '2026-09-02T00:00:00',
    })).rejects.toMatchObject({
      message: 'Não foi possível concluir a operação. Tente novamente.',
    });
  });
});

describe('validação do período', () => {
  it('normaliza datas sem segundos', () => {
    expect(normalizarDataHora('2026-09-01T10:30')).toBe('2026-09-01T10:30:00');
  });

  it('aceita o intervalo máximo de 31 dias', () => {
    expect(validarPeriodoConsulta('2026-09-01T00:00:00', '2026-10-02T00:00:00')).toBeNull();
  });

  it('rejeita fim anterior ou igual ao início', () => {
    expect(validarPeriodoConsulta('2026-09-02T00:00:00', '2026-09-01T00:00:00'))
      .toBe('A data final deve ser posterior à data inicial.');
  });

  it('rejeita períodos maiores que 31 dias', () => {
    expect(validarPeriodoConsulta('2026-09-01T00:00:00', '2026-10-02T00:00:01'))
      .toBe('O período consultado não pode ultrapassar 31 dias.');
  });
});
