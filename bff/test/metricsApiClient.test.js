import assert from 'node:assert/strict';
import { test } from 'node:test';
import {
  createMetricsApiClient,
  MetricsApiConfigurationError,
  MetricsApiResponseError,
} from '../src/infrastructure/metricsApiClient.js';

test('encaminha período e token do usuário para a API de métricas', async () => {
  let request;
  const client = createMetricsApiClient({
    baseUrl: 'http://metrics-api:8080',
    dashboardPaths: { collaborator: '/api/v1/metricas/colaborador' },
    fetchImplementation: async (url, options) => {
      request = { url: new URL(url), options };
      return Response.json({ metrics: [] });
    },
  });

  const result = await client.getDashboard({
    view: 'collaborator',
    period: 'BIMONTHLY',
    authorization: 'Bearer user-token',
  });

  assert.equal(request.url.pathname, '/api/v1/metricas/colaborador');
  assert.equal(request.url.searchParams.get('period'), 'BIMONTHLY');
  assert.equal(request.options.headers.Authorization, 'Bearer user-token');
  assert.deepEqual(result, { metrics: [] });
});

test('retorna indisponibilidade segura quando endpoint ainda não foi configurado', async () => {
  const client = createMetricsApiClient({ baseUrl: 'http://backend:8080' });
  await assert.rejects(
    client.getDashboard({ view: 'collaborator', period: 'BIMONTHLY', authorization: 'Bearer token' }),
    MetricsApiConfigurationError,
  );
});

test('preserva negação de acesso da API e não repassa erros internos do upstream', async () => {
  const forbiddenClient = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    dashboardPaths: { collaborator: '/metrics' },
    fetchImplementation: async () => new Response(null, { status: 403 }),
  });
  const internalErrorClient = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    dashboardPaths: { collaborator: '/metrics' },
    fetchImplementation: async () => new Response('stacktrace', { status: 500 }),
  });

  await assert.rejects(
    forbiddenClient.getDashboard({ view: 'collaborator', period: 'BIMONTHLY', authorization: 'Bearer token' }),
    (error) => error instanceof MetricsApiResponseError && error.status === 403,
  );
  await assert.rejects(
    internalErrorClient.getDashboard({ view: 'collaborator', period: 'BIMONTHLY', authorization: 'Bearer token' }),
    (error) => error instanceof MetricsApiResponseError && error.status === 502 && !error.message.includes('stacktrace'),
  );
});

test('rejeita resposta de sucesso que não seja um objeto JSON', async () => {
  const client = createMetricsApiClient({
    baseUrl: 'http://backend:8080',
    dashboardPaths: { collaborator: '/metrics' },
    fetchImplementation: async () => Response.json([]),
  });

  await assert.rejects(
    client.getDashboard({ view: 'collaborator', period: 'BIMONTHLY', authorization: 'Bearer token' }),
    (error) => error instanceof MetricsApiResponseError && error.status === 502,
  );
});
