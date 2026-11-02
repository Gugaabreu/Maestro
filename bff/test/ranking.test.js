import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createRequestHandler } from '../src/server.js';

const recorded = [];
const weights = { met03: 2, met04: 5, met09: 3, configurado: true };
const ranking = {
  formulaVersion: 'ranking-v2-zscore-1',
  periodo: { inicioInclusivo: '2026-08-01T00:00:00', fimExclusivo: '2026-10-01T00:00:00' },
  pesos: weights,
  metricas: [
    { metricId: 'MET-03', unidade: 'TOKENS_POR_CHAMADA', direcao: 'MENOR_MELHOR' },
    { metricId: 'MET-04', unidade: 'PERCENTUAL', direcao: 'MAIOR_MELHOR' },
    { metricId: 'MET-09', unidade: 'PERCENTUAL', direcao: 'MENOR_MELHOR' },
  ],
  quantidadePosicoes: 1,
  colaboradores: [],
};

function handler() {
  return createRequestHandler({
    now: () => new Date('2026-10-21T12:00:00.000Z'),
    metricsApi: {
      getMetrics: async () => ({ formulaVersion: 'v', periodo: {}, metricas: [] }),
      getRanking: async (input) => { recorded.push({ kind: 'ranking', ...input }); return ranking; },
      getRankingWeights: async (input) => { recorded.push({ kind: 'weights', ...input }); return weights; },
      saveRankingWeights: async (input) => { recorded.push({ kind: 'save', ...input }); return { ...input.weights, configurado: true }; },
    },
  });
}

async function request(app, method, url, { authorization = 'Bearer test', body } = {}) {
  const result = { status: 0, body: null };
  const request = {
    method, url, headers: { authorization },
    async *[Symbol.asyncIterator]() { if (body !== undefined) yield Buffer.from(JSON.stringify(body)); },
  };
  await app(request, {
    writeHead(status) { result.status = status; },
    end(payload) { result.body = payload ? JSON.parse(payload) : null; },
  });
  return result;
}

test('gestor consulta ranking no período escolhido sem escolher departamento', async () => {
  recorded.length = 0;
  const response = await request(handler(), 'GET', '/api/bff/ranking/manager?period=QUARTERLY');
  assert.equal(response.status, 200);
  assert.equal(recorded[0].kind, 'ranking');
  assert.equal(recorded[0].departmentId, undefined);
  assert.deepEqual(recorded[0].range, { inicio: '2026-07-01T00:00:00', fim: '2026-10-01T00:00:00' });
  assert.equal(response.body.formulaVersion, 'ranking-v2-zscore-1');
});

test('admin da empresa precisa indicar departamento e recebe o ranking daquele recorte', async () => {
  recorded.length = 0;
  const response = await request(handler(), 'GET', '/api/bff/ranking/company-admin?period=SEMESTERLY&departmentId=DEP-7');
  assert.equal(response.status, 200);
  assert.equal(recorded[0].departmentId, 'DEP-7');
  assert.deepEqual(recorded[0].range, { inicio: '2026-04-01T00:00:00', fim: '2026-10-01T00:00:00' });
});

test('ranking acompanha o mês escolhido no dashboard', async () => {
  recorded.length = 0;
  const response = await request(handler(), 'GET', '/api/bff/ranking/company-admin?period=MONTHLY&referenceMonth=2026-07&departmentId=DEP-7');
  assert.equal(response.status, 200);
  assert.deepEqual(recorded[0].range, { inicio: '2026-07-01T00:00:00', fim: '2026-08-01T00:00:00' });
});

test('BFF protege filtros, autenticação e configuração de pesos', async () => {
  const app = handler();
  assert.equal((await request(app, 'GET', '/api/bff/ranking/manager')).status, 200);
  assert.equal((await request(app, 'GET', '/api/bff/ranking/manager?departmentId=DEP-OUTRO')).status, 400);
  assert.equal((await request(app, 'GET', '/api/bff/ranking/company-admin')).status, 400);
  assert.equal((await request(app, 'GET', '/api/bff/ranking/company-admin/weights', { authorization: '' })).status, 401);
  const saved = await request(app, 'PUT', '/api/bff/ranking/company-admin/weights', { body: { met03: 1, met04: 5, met09: 3 } });
  assert.equal(saved.status, 200);
  assert.deepEqual(saved.body, { met03: 1, met04: 5, met09: 3, configurado: true });
  const invalid = await request(app, 'PUT', '/api/bff/ranking/company-admin/weights', { body: { met03: 0, met04: 5, met09: 3 } });
  assert.equal(invalid.status, 400);
});
