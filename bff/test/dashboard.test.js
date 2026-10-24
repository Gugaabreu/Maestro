import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createRequestHandler } from '../src/server.js';

const calls = [];
const metric = {
  metricId: 'MET-01', valor: 0, unidade: 'CHAMADAS', status: 'CONCLUSIVO',
  cobertura: { total: 0, comDadosObrigatorios: 0, percentual: null, completa: false, observacao: 'Sem registros.' },
};

const metricUnits = [
  'CHAMADAS', 'PERCENTUAL', 'TOKENS_POR_CHAMADA', 'PERCENTUAL', 'USD',
  'USD_POR_CHAMADA', 'PERCENTUAL', 'PERCENTUAL_CUSTO_SEM_MODELO', 'PERCENTUAL',
  'EVENTOS_POR_10000_CHAMADAS',
];
const allMetrics = Array.from({ length: 10 }, (_, index) => ({
  ...metric,
  metricId: `MET-${String(index + 1).padStart(2, '0')}`,
  valor: index === 0 ? 0 : index + 1,
  unidade: metricUnits[index],
}));

function makeHandler({ status = 200 } = {}) {
  return createRequestHandler({
    now: () => new Date('2026-10-21T12:00:00.000Z'),
    metricsApi: {
      getDashboardFilterOptions: async () => ({
        tools: [{ id: 'TOOL-1', name: 'Ferramenta Um', provider: 'Fornecedor' }],
      }),
      getMetrics: async (request) => {
        calls.push(request);
        if (status !== 200) {
          const error = new Error('negado');
          error.status = status;
          throw error;
        }
        return {
          formulaVersion: '1.0-rc6',
          periodo: { inicioInclusivo: request.range.inicio, fimExclusivo: request.range.fim },
          metricas: [metric],
        };
      },
    },
  });
}

async function request(handler, method, url, headers = {}) {
  const response = { status: null, headers: null, body: null };
  await handler({ method, url, headers }, {
    writeHead(status, responseHeaders) { response.status = status; response.headers = responseHeaders; },
    end(body) { response.body = JSON.parse(body); },
  });
  return response;
}

test('health check responde sem depender da API', async () => {
  const response = await request(makeHandler(), 'GET', '/health');
  assert.equal(response.status, 200);
  assert.deepEqual(response.body, { status: 'UP' });
});

test('consulta períodos selecionados e o período anterior da mesma duração', async () => {
  calls.length = 0;
  const response = await request(makeHandler(), 'GET', '/api/bff/dashboards/collaborator?period=QUARTERLY', {
    authorization: 'Bearer token',
  });

  assert.equal(response.status, 200);
  assert.equal(calls.length, 2);
  assert.deepEqual(calls[0].range, { inicio: '2026-07-01T00:00:00', fim: '2026-10-01T00:00:00' });
  assert.deepEqual(calls[1].range, { inicio: '2026-04-01T00:00:00', fim: '2026-07-01T00:00:00' });
  assert.equal(response.body.metrics[0].atual.valor, 0);
  assert.equal(response.body.metrics[0].anterior.valor, 0);
  assert.equal(response.body.formulaVersion, '1.0-rc6');
});

test('calcula corretamente intervalos bimestrais e semestrais completos', async () => {
  calls.length = 0;
  const handler = makeHandler();
  await request(handler, 'GET', '/api/bff/dashboards/manager?period=BIMONTHLY', { authorization: 'Bearer token' });
  assert.deepEqual(calls[0].range, { inicio: '2026-08-01T00:00:00', fim: '2026-10-01T00:00:00' });
  assert.deepEqual(calls[1].range, { inicio: '2026-06-01T00:00:00', fim: '2026-08-01T00:00:00' });

  calls.length = 0;
  await request(handler, 'GET', '/api/bff/dashboards/company-admin?period=SEMESTERLY', { authorization: 'Bearer token' });
  assert.deepEqual(calls[0].range, { inicio: '2026-04-01T00:00:00', fim: '2026-10-01T00:00:00' });
  assert.deepEqual(calls[1].range, { inicio: '2025-10-01T00:00:00', fim: '2026-04-01T00:00:00' });
});

test('repassa somente filtros de período e filtros organizacionais aceitos', async () => {
  calls.length = 0;
  const response = await request(makeHandler(), 'GET',
    '/api/bff/dashboards/manager?period=SEMESTERLY&departmentId=DEP-2&toolId=TOOL-1',
    { authorization: 'Bearer token' });

  assert.equal(response.status, 200);
  assert.deepEqual(calls[0].filters, { departmentId: 'DEP-2', toolId: 'TOOL-1' });
  assert.equal('companyId' in calls[0].filters, false);
});

test('lista somente ferramentas autorizadas para a empresa da sessão', async () => {
  const response = await request(makeHandler(), 'GET', '/api/bff/dashboards/manager/filters', {
    authorization: 'Bearer token',
  });

  assert.equal(response.status, 200);
  assert.deepEqual(response.body, {
    tools: [{ id: 'TOOL-1', name: 'Ferramenta Um', provider: 'Fornecedor' }],
  });
});

test('rejeita ferramenta manipulada fora do catálogo autorizado', async () => {
  calls.length = 0;
  const response = await request(makeHandler(), 'GET',
    '/api/bff/dashboards/manager?period=BIMONTHLY&toolId=TOOL-FORA-DO-ESCOPO',
    { authorization: 'Bearer token' });

  assert.equal(response.status, 403);
  assert.equal(response.body.code, 'FORBIDDEN');
  assert.equal(calls.length, 0);
});

test('permite ao fluxo de plataforma consultar a empresa selecionada usando autorização do backend', async () => {
  calls.length = 0;
  const handler = makeHandler();
  const response = await request(handler, 'GET',
    '/api/bff/dashboards/platform-admin?companyId=COMP-9&period=QUARTERLY',
    { authorization: 'Bearer platform-token' });

  assert.equal(response.status, 200);
  assert.equal(calls.length, 2);
  assert.equal(calls[0].companyId, 'COMP-9');
  assert.equal(calls[1].companyId, 'COMP-9');
  assert.equal(calls[0].authorization, 'Bearer platform-token');
});

test('exige empresa no fluxo de plataforma e não aceita empresa em rotas de tenant', async () => {
  const handler = makeHandler();
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/platform-admin', { authorization: 'Bearer token' })).status, 400);
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/company-admin?companyId=COMP-9', { authorization: 'Bearer token' })).status, 400);
});

test('exige empresa também ao listar filtros da plataforma e proíbe seleção em rotas tenant', async () => {
  const handler = makeHandler();
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/platform-admin/filters', { authorization: 'Bearer token' })).status, 400);
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/company-admin/filters?companyId=COMP-9', { authorization: 'Bearer token' })).status, 400);
});

test('mantém ausente da resposta separada de métrica inconclusiva', async () => {
  const handler = createRequestHandler({
    now: () => new Date('2026-10-21T12:00:00.000Z'),
    metricsApi: {
      getMetrics: async ({ range }) => ({
        formulaVersion: '1.0-rc6',
        periodo: { inicioInclusivo: range.inicio, fimExclusivo: range.fim },
        metricas: range.inicio === '2026-08-01T00:00:00'
          ? [metric]
          : [metric, { ...metric, metricId: 'MET-02', valor: null, status: 'INCONCLUSIVO' }],
      }),
    },
  });
  const response = await request(handler, 'GET', '/api/bff/dashboards/collaborator', { authorization: 'Bearer token' });
  const absent = response.body.metrics.find((item) => item.metricId === 'MET-02');
  assert.equal(absent.atual, null);
  assert.equal(absent.anterior.status, 'INCONCLUSIVO');
  assert.equal(absent.anterior.valor, null);
});

test('rejeita sem autenticação, período inválido, parâmetros repetidos e alteração de identidade', async () => {
  const handler = makeHandler();
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/collaborator')).status, 401);
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/collaborator?period=YEARLY', { authorization: 'Bearer token' })).status, 400);
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/collaborator?period=QUARTERLY&period=SEMESTERLY', { authorization: 'Bearer token' })).status, 400);
  assert.equal((await request(handler, 'GET', '/api/bff/dashboards/collaborator?employeeId=other', { authorization: 'Bearer token' })).status, 400);
});

test('preserva respostas 401/403 do backend sem expor detalhes internos', async () => {
  const response = await request(makeHandler({ status: 403 }), 'GET', '/api/bff/dashboards/collaborator', {
    authorization: 'Bearer token',
  });
  assert.equal(response.status, 403);
  assert.equal(response.body.code, 'FORBIDDEN');
  assert.equal(response.body.message.includes('negado'), false);
});

test('propaga MET-01 a MET-10 para os quatro perfis sem alterar zero valido, periodo ou cobertura', async () => {
  const profiles = [
    ['/api/bff/dashboards/collaborator?period=QUARTERLY', 'Bearer collaborator-token'],
    ['/api/bff/dashboards/manager?period=QUARTERLY', 'Bearer manager-token'],
    ['/api/bff/dashboards/company-admin?period=QUARTERLY', 'Bearer tenant-admin-token'],
    ['/api/bff/dashboards/platform-admin?period=QUARTERLY&companyId=COMP-1', 'Bearer platform-admin-token'],
  ];
  const handler = createRequestHandler({
    now: () => new Date('2026-10-21T12:00:00.000Z'),
    metricsApi: {
      getMetrics: async ({ range }) => ({
        formulaVersion: '1.0-rc6',
        periodo: { inicioInclusivo: range.inicio, fimExclusivo: range.fim },
        metricas: allMetrics,
      }),
    },
  });

  for (const [path, authorization] of profiles) {
    const response = await request(handler, 'GET', path, { authorization });
    assert.equal(response.status, 200, path);
    assert.deepEqual(response.body.metrics.map(({ metricId }) => metricId),
      allMetrics.map(({ metricId }) => metricId));
    assert.equal(response.body.metrics[0].atual.valor, 0);
    assert.equal(response.body.metrics[0].atual.status, 'CONCLUSIVO');
    assert.deepEqual(response.body.metrics[0].atual.cobertura, metric.cobertura);
    assert.deepEqual(response.body.metrics.map(({ atual }) => atual.unidade), metricUnits);
    assert.deepEqual(response.body.currentPeriod, {
      inicioInclusivo: '2026-07-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00',
    });
    assert.equal(response.body.formulaVersion, '1.0-rc6');
  }
});
