import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  createMetricsApiClient, MetricsApiConfigurationError, MetricsApiResponseError,
} from '../src/infrastructure/metricsApiClient.js';

function bearer(companyId = 'TENANT-1') {
  const payload = Buffer.from(JSON.stringify({ company_id: companyId })).toString('base64url');
  return `Bearer e30.${payload}.assinatura`;
}

function metric(overrides = {}) {
  return {
    metricId: 'MET-01', valor: 0, unidade: 'CHAMADAS', status: 'CONCLUSIVO',
    cobertura: { total: 0, comDadosObrigatorios: 0, percentual: null, completa: false, observacao: 'Sem registros.' },
    ...overrides,
  };
}

function responseFor(url, metrics = [metric()]) {
  return {
    formulaVersion: '1.0-rc6',
    periodo: { inicioInclusivo: url.searchParams.get('inicio'), fimExclusivo: url.searchParams.get('fim') },
    metricas: metrics,
  };
}

const range = { inicio: '2026-08-01T00:00:00', fim: '2026-10-01T00:00:00' };

test('usa o endpoint SUI-356, propaga autenticação e parâmetros de data/filtros', async () => {
  let request;
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async (url, options) => {
      request = { url: new URL(url), options };
      return Response.json(responseFor(new URL(url)));
    },
  });
  const result = await client.getMetrics({
    authorization: bearer(), range, filters: { departmentId: 'DEP-1', toolId: 'TOOL-1' },
  });

  assert.equal(request.url.pathname, '/api/v1/empresas/TENANT-1/metricas');
  assert.equal(request.url.searchParams.get('inicio'), range.inicio);
  assert.equal(request.url.searchParams.get('fim'), range.fim);
  assert.equal(request.url.searchParams.get('departamentoId'), 'DEP-1');
  assert.equal(request.url.searchParams.get('ferramentaId'), 'TOOL-1');
  assert.equal(request.options.headers.Authorization, bearer());
  assert.equal(result.metricas[0].valor, 0);
});

test('consulta o catálogo do tenant e devolve ferramentas únicas em ordem alfabética', async () => {
  let request;
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async (url, options) => {
      request = { url: new URL(url), options };
      return Response.json([
        { ferramentaId: 'TOOL-2', ferramenta: 'Zeta', provedor: 'Fornecedor', modeloId: 'M-1' },
        { ferramentaId: 'TOOL-1', ferramenta: 'Alfa', provedor: 'Fornecedor', modeloId: 'M-2' },
        { ferramentaId: 'TOOL-1', ferramenta: 'Alfa', provedor: 'Fornecedor', modeloId: 'M-3' },
      ]);
    },
  });

  const result = await client.getDashboardFilterOptions({ authorization: bearer() });

  assert.equal(request.url.pathname, '/api/v1/empresas/TENANT-1/catalogo-modelos');
  assert.equal(request.options.headers.Authorization, bearer());
  assert.deepEqual(result.tools, [
    { id: 'TOOL-1', name: 'Alfa', provider: 'Fornecedor' },
    { id: 'TOOL-2', name: 'Zeta', provider: 'Fornecedor' },
  ]);
});

test('recusa catálogo inconsistente sem repassar campos desconhecidos', async () => {
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async () => Response.json([
      { ferramentaId: 'TOOL-1', ferramenta: 'Alfa', provedor: 'Fornecedor' },
      { ferramentaId: 'TOOL-1', ferramenta: 'Outro nome', provedor: 'Fornecedor' },
    ]),
  });

  await assert.rejects(client.getDashboardFilterOptions({ authorization: bearer() }), MetricsApiResponseError);
});

test('remove campos não permitidos e mantém unidade, estado, cobertura e fórmula', async () => {
  const source = metric({ prompt: 'segredo', resposta: 'segredo', pessoaId: 'P-1' });
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async (url) => Response.json(responseFor(new URL(url), [source])),
  });
  const result = await client.getMetrics({ authorization: bearer(), range });

  assert.equal(result.formulaVersion, '1.0-rc6');
  assert.equal(result.metricas[0].unidade, 'CHAMADAS');
  assert.equal(result.metricas[0].status, 'CONCLUSIVO');
  assert.equal(result.metricas[0].cobertura.total, 0);
  assert.equal('prompt' in result.metricas[0], false);
  assert.equal('resposta' in result.metricas[0], false);
  assert.equal('pessoaId' in result.metricas[0], false);
});

test('aceita a MET-11 sem expor campos extras do backend', async () => {
  const source = metric({ metricId: 'MET-11', valor: 4.2, unidade: 'MEDIA_LIKERT_1_A_5', prompt: 'segredo' });
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async (url) => Response.json(responseFor(new URL(url), [source])),
  });
  const result = await client.getMetrics({ authorization: bearer(), range });
  assert.equal(result.metricas[0].valor, 4.2);
  assert.equal('prompt' in result.metricas[0], false);
});

test('preserva estado inconclusivo de denominador zero sem converter null para zero', async () => {
  const unavailable = metric({
    valor: null, status: 'INCONCLUSIVO',
    cobertura: { total: 4, comDadosObrigatorios: 4, percentual: 100, completa: true, observacao: 'Orçamento configurado com denominador zero.' },
  });
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async (url) => Response.json(responseFor(new URL(url), [unavailable])),
  });
  const result = await client.getMetrics({ authorization: bearer(), range });
  assert.equal(result.metricas[0].valor, null);
  assert.equal(result.metricas[0].status, 'INCONCLUSIVO');
});

test('recusa sessão sem empresa e configuração inválida', async () => {
  const client = createMetricsApiClient({ baseUrl: 'http://backend:8080' });
  await assert.rejects(client.getMetrics({ authorization: bearer(''), range }),
    (error) => error instanceof MetricsApiResponseError && error.status === 401);
  await assert.rejects(createMetricsApiClient({ baseUrl: 'file:///tmp' }).getMetrics({ authorization: bearer(), range }),
    MetricsApiConfigurationError);
});

test('usa a empresa explicitamente selecionada apenas para a rota privilegiada e encaminha o JWT ao backend', async () => {
  let request;
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async (url, options) => {
      request = { url: new URL(url), options };
      return Response.json(responseFor(new URL(url)));
    },
  });
  await client.getMetrics({ authorization: 'Bearer platform-token', companyId: 'COMP-9', range });

  assert.equal(request.url.pathname, '/api/v1/empresas/COMP-9/metricas');
  assert.equal(request.options.headers.Authorization, 'Bearer platform-token');
});

test('preserva 403 do backend e oculta mensagens internas de falha', async () => {
  const forbidden = createMetricsApiClient({
    baseUrl: 'http://backend:8080', fetchImplementation: async () => new Response('segredo interno', { status: 403 }),
  });
  await assert.rejects(forbidden.getMetrics({ authorization: bearer(), range }),
    (error) => error instanceof MetricsApiResponseError && error.status === 403 && !error.message.includes('segredo interno'));

  const invalid = createMetricsApiClient({
    baseUrl: 'http://backend:8080', fetchImplementation: async () => Response.json({ metrics: [] }),
  });
  await assert.rejects(invalid.getMetrics({ authorization: bearer(), range }), MetricsApiResponseError);
});

test('consulta ranking e configura pesos encaminhando autenticação e escopo ao backend', async () => {
  const requests = [];
  const ranking = {
    formulaVersion: 'ranking-v2-zscore-1',
    periodo: { inicioInclusivo: range.inicio, fimExclusivo: range.fim },
    pesos: { met03: 1, met04: 5, met09: 3, configurado: true },
    metricas: [
      { metricId: 'MET-03', unidade: 'TOKENS_POR_CHAMADA', direcao: 'MENOR_MELHOR' },
      { metricId: 'MET-04', unidade: 'PERCENTUAL', direcao: 'MAIOR_MELHOR' },
      { metricId: 'MET-09', unidade: 'PERCENTUAL', direcao: 'MENOR_MELHOR' },
    ],
    quantidadePosicoes: 1,
    colaboradores: [{ funcionarioId: 'F-1', nome: 'Pessoa', posicao: 1, dentroDoTop: true,
      pontuacaoFinal: 0.75, estadoDados: 'ELEGIVEL', metricasInconclusivas: [], prompt: 'não repassar' }],
  };
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation: async (url, options = {}) => {
      requests.push({ url: new URL(url), options });
      if (new URL(url).pathname.endsWith('/pesos')) return Response.json({ met03: 1, met04: 5, met09: 3, configurado: true });
      return Response.json(ranking);
    },
  });

  const result = await client.getRanking({ authorization: bearer(), range, departmentId: 'DEP-1' });
  await client.getRankingWeights({ authorization: bearer() });
  await client.saveRankingWeights({ authorization: bearer(), weights: { met03: 1, met04: 5, met09: 3 } });

  assert.equal(requests[0].url.pathname, '/api/v1/empresas/TENANT-1/ranking');
  assert.equal(requests[0].url.searchParams.get('departamentoId'), 'DEP-1');
  assert.equal(requests[0].options.headers.Authorization, bearer());
  assert.equal(result.colaboradores[0].pontuacaoFinal, 0.75);
  assert.equal('prompt' in result.colaboradores[0], false);
  assert.equal(requests[1].url.pathname, '/api/v1/empresas/TENANT-1/ranking/pesos');
  assert.equal(requests[2].options.method, 'PUT');
  assert.deepEqual(JSON.parse(requests[2].options.body), { met03: 1, met04: 5, met09: 3 });
});
