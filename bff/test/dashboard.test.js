import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createRequestHandler } from '../src/server.js';
import { createMetricsApiClient } from '../src/infrastructure/metricsApiClient.js';

const calls = [];

function makeHandler() {
  return createRequestHandler({
    metricsApi: {
      getDashboard: async (request) => {
        calls.push(request);
        return {
          period: request.period,
          currentPeriod: { label: 'Período atual', from: '2026-08-01', to: '2026-09-30' },
          previousPeriod: { label: 'Período anterior', from: '2026-06-01', to: '2026-07-31' },
          metrics: {
            aiCalls: { value: 10, previousValue: 8, status: 'AVAILABLE', coveragePercent: 100 },
            tokensPerCall: { value: 500, previousValue: 520, status: 'AVAILABLE', coveragePercent: 100 },
            successRate: { value: 98, previousValue: 95, status: 'AVAILABLE', coveragePercent: 100 },
          },
        };
      },
    },
  });
}

async function request(handler, method, url, headers = {}) {
  const response = { status: null, headers: null, body: null };
  await handler(
    { method, url, headers },
    {
      writeHead(status, responseHeaders) {
        response.status = status;
        response.headers = responseHeaders;
      },
      end(body) {
        response.body = JSON.parse(body);
      },
    },
  );
  return response;
}

test('health check responde sem depender da API de métricas', async () => {
  const response = await request(makeHandler(), 'GET', '/health');
  assert.equal(response.status, 200);
  assert.deepEqual(response.body, { status: 'UP' });
});

test('repassa período e bearer token sem aceitar identidade do colaborador', async () => {
  const response = await request(
    makeHandler(), 'GET', '/api/bff/dashboards/collaborator?period=QUARTERLY',
    { authorization: 'Bearer token-valido' },
  );

  assert.equal(response.status, 200);
  assert.equal(response.body.period, 'QUARTERLY');
  assert.equal(calls.at(-1).period, 'QUARTERLY');
  assert.equal(calls.at(-1).authorization, 'Bearer token-valido');
  assert.equal('userId' in calls.at(-1), false);
  assert.equal('employeeId' in calls.at(-1), false);
});

test('encaminha visões de gestor e admin sem aceitar filtro de departamento ou empresa', async () => {
  const manager = await request(makeHandler(), 'GET', '/api/bff/dashboards/manager?period=SEMESTERLY', {
    authorization: 'Bearer token-gestor',
  });
  const companyAdmin = await request(makeHandler(), 'GET', '/api/bff/dashboards/company-admin', {
    authorization: 'Bearer token-admin',
  });

  assert.equal(manager.status, 200);
  assert.equal(calls.at(-2).view, 'manager');
  assert.equal(calls.at(-2).period, 'SEMESTERLY');
  assert.equal(companyAdmin.status, 200);
  assert.equal(calls.at(-1).view, 'company-admin');
  assert.equal('departmentId' in calls.at(-1), false);
  assert.equal('companyId' in calls.at(-1), false);
});

test('rejeita chamada sem bearer token', async () => {
  const response = await request(makeHandler(), 'GET', '/api/bff/dashboards/collaborator');
  assert.equal(response.status, 401);
  assert.equal(response.body.code, 'UNAUTHORIZED');
});

test('devolve a negação de acesso da API sem expor detalhes internos', async () => {
  const metricsApi = createMetricsApiClient({
    baseUrl: 'http://metrics-api:8080',
    dashboardPaths: { collaborator: '/metrics/collaborator' },
    fetchImplementation: async () => new Response('detalhe interno', { status: 403 }),
  });
  const handler = createRequestHandler({ metricsApi });
  const response = await request(handler, 'GET', '/api/bff/dashboards/collaborator', {
    authorization: 'Bearer token-sem-permissao',
  });

  assert.equal(response.status, 403);
  assert.equal(response.body.code, 'FORBIDDEN');
  assert.equal(response.body.message.includes('detalhe interno'), false);
});

test('rejeita período inválido e filtros que tentem alterar o escopo', async () => {
  const invalidPeriod = await request(makeHandler(), 'GET',
    '/api/bff/dashboards/collaborator?period=YEARLY', { authorization: 'Bearer token-valido' });
  const userOverride = await request(makeHandler(), 'GET',
    '/api/bff/dashboards/collaborator?employeeId=outro-usuario', { authorization: 'Bearer token-valido' });

  assert.equal(invalidPeriod.status, 400);
  assert.equal(userOverride.status, 400);
});

test('preserva zero válido, ausência e resultado inconclusivo recebidos da API', async () => {
  const handler = createRequestHandler({
    metricsApi: {
      getDashboard: async () => ({
        metrics: {
          zeroValid: { value: 0, status: 'AVAILABLE', coveragePercent: 100 },
          sourceMissing: { value: null, status: 'NO_DATA', coveragePercent: 0 },
          denominatorZero: { value: null, status: 'INCONCLUSIVE', coveragePercent: 0 },
        },
      }),
    },
  });
  const response = await request(handler, 'GET', '/api/bff/dashboards/collaborator', {
    authorization: 'Bearer token-colaborador',
  });

  assert.equal(response.status, 200);
  assert.equal(response.body.metrics.zeroValid.value, 0);
  assert.equal(response.body.metrics.sourceMissing.value, null);
  assert.equal(response.body.metrics.sourceMissing.status, 'NO_DATA');
  assert.equal(response.body.metrics.denominatorZero.status, 'INCONCLUSIVE');
  assert.equal('dataSource' in response.body, false);
});
