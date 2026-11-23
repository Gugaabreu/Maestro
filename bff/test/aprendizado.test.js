import assert from 'node:assert/strict';
import { Readable } from 'node:stream';
import { test } from 'node:test';
import { createLearningApiClient } from '../src/infrastructure/learningApiClient.js';
import { createRequestHandler } from '../src/server.js';

const base = '/api/bff/aprendizado';
const upstreamBase = 'http://backend:8080/api/v1/empresas/C01/aprendizado';
const offerId = '8fd4e200-9e32-43f1-98e6-9f3540104b3a';
const screen = 'PAINEL_COLABORADOR';
const exercise = 'Use [CLIENTE_FICTICIO] para classificar uma reclamação.';
const key = 'aprendizado-tentativa-001';

function bearer(companyId = 'C01') {
  const payload = Buffer.from(JSON.stringify({ company_id: companyId, sub: 'colaborador-1' }));
  return 'Bearer e30.' + payload.toString('base64url') + '.test';
}

async function call(handler, path, { method = 'GET', headers = {}, body, authorization = bearer() } = {}) {
  const request = Object.assign(Readable.from(body === undefined ? [] : [body]), {
    url: base + path,
    method,
    headers: { authorization, ...headers },
  });
  const response = {
    writeHead(status, responseHeaders) {
      this.status = status;
      this.headers = responseHeaders;
    },
    end(content) {
      this.body = content === undefined ? undefined : JSON.parse(content);
    },
  };
  await handler(request, response);
  return response;
}

function setup(backend) {
  const calls = [];
  const learningApi = createLearningApiClient({
    baseUrl: 'http://backend:8080',
    fetchImplementation(url, options) {
      calls.push({ url: url.toString(), options });
      return backend(url, options);
    },
  });
  return { handler: createRequestHandler({ learningApi }), calls };
}

test('encaminha somente o período contratado do catálogo de eficácia', async () => {
  const resposta = {
    inicio: '2026-08-01', fim: '2026-11-01', escopo: 'EMPRESA', escopoId: null,
    amostraMinima: 5, ressalvaCausalidade: 'Comparação descritiva.', licoes: [], campoInterno: 'não expor',
  };
  const { handler, calls } = setup(() => Response.json(resposta));

  const result = await call(handler, '/catalogo-eficacia?inicio=2026-08-01&fim=2026-11-01');

  assert.equal(result.status, 200);
  assert.deepEqual(result.body, {
    inicio: resposta.inicio, fim: resposta.fim, escopo: resposta.escopo, escopoId: null,
    amostraMinima: 5, ressalvaCausalidade: resposta.ressalvaCausalidade, licoes: [],
  });
  assert.equal(calls[0].url, upstreamBase + '/catalogo-eficacia?inicio=2026-08-01&fim=2026-11-01');
  assert.equal((await call(handler, '/catalogo-eficacia?inicio=2026-11-01&fim=2026-08-01')).status, 400);
  assert.equal((await call(handler, '/catalogo-eficacia?inicio=2026-08-01&fim=2026-11-01&employee=x')).status, 400);
});

test('rejeita catálogo de eficácia malformado retornado pelo backend', async () => {
  const { handler } = setup(() => Response.json({ inicio: '2026-08-01', fim: '2026-11-01', licoes: [] }));
  const result = await call(handler, '/catalogo-eficacia?inicio=2026-08-01&fim=2026-11-01');
  assert.equal(result.status, 502);
  assert.equal(result.body.code, 'DASHBOARD_ERROR');
});

test('rejeita contagens pequenas ou valores presentes em medidas suprimidas', async () => {
  const medida = { valor: null, denominador: null, suprimida: true, significado: 'Suprimida.' };
  const variacao = {
    valorAnterior: null, valorPosterior: null, variacaoPercentual: null,
    denominador: null, suprimida: true, significado: 'Suprimida.',
  };
  const item = {
    licaoId: '1', codigo: 'ML-01', titulo: 'Lição', versao: 'v1', papel: 'MANAGER', origem: 'CURADA',
    demonstracao: false, classificacao: 'SEM_EVIDENCIA', evidencia: 'Agregada.', recomendacao: 'Coletar dados.',
    alcance: { oferecidas: 5, iniciadas: 1, concluidas: 1, denominador: 5, suprimida: false },
    utilidade: medida, desafio: medida, taxaSucesso: variacao, tokensPorChamada: variacao,
  };
  const resposta = {
    inicio: '2026-08-01', fim: '2026-11-01', escopo: 'DEPARTAMENTO', escopoId: 'D01',
    amostraMinima: 5, ressalvaCausalidade: 'Descritiva.', licoes: [item],
  };
  const pequeno = setup(() => Response.json(resposta));
  assert.equal((await call(pequeno.handler, '/catalogo-eficacia?inicio=2026-08-01&fim=2026-11-01')).status, 502);

  resposta.licoes[0].alcance = { oferecidas: null, iniciadas: null, concluidas: null, denominador: null, suprimida: true };
  resposta.licoes[0].utilidade = { ...medida, valor: 4 };
  const suprimidoComValor = setup(() => Response.json(resposta));
  assert.equal((await call(suprimidoComValor.handler, '/catalogo-eficacia?inicio=2026-08-01&fim=2026-11-01')).status, 502);

  resposta.licoes[0].utilidade = { valor: null, denominador: 5, suprimida: false, significado: 'Média.' };
  const agregadoSemValor = setup(() => Response.json(resposta));
  assert.equal((await call(agregadoSemValor.handler, '/catalogo-eficacia?inicio=2026-08-01&fim=2026-11-01')).status, 502);
});

test('encaminha somente a operação declarada, o contexto e o Bearer original', async () => {
  const { handler, calls } = setup(() => Response.json({ ofertas: [], catalogo: [] }));
  const result = await call(handler, '/ofertas?tela=' + screen);
  assert.equal(result.status, 200);
  assert.equal(result.headers['Cache-Control'], 'no-store');
  assert.deepEqual(result.body, { ofertas: [], catalogo: [] });
  assert.equal(calls[0].url, upstreamBase + '/ofertas?tela=' + screen);
  assert.equal(calls[0].options.headers.Authorization, bearer());

  for (const [operation, body] of [
    ['contextuais', { tela: screen }],
    ['pedidos', { codigoTecnica: 'ML-P01' }],
  ]) {
    const result = await call(handler, '/ofertas/' + operation, {
      method: 'POST',
      body: JSON.stringify(body),
      headers: { 'idempotency-key': key },
    });
    const { url, options } = calls.at(-1);
    assert.equal(result.status, 200);
    assert.equal(url, upstreamBase + '/ofertas/' + operation);
    assert.equal(options.method, 'POST');
    assert.deepEqual(JSON.parse(options.body), body);
    assert.equal(options.headers['Idempotency-Key'], undefined);
  }
  assert.equal(calls.length, 3);
});

test('encaminha a tela e somente os dados do contexto contratados para cada painel', async () => {
  const { handler, calls } = setup(() => Response.json({ ofertas: [], catalogo: [] }));
  const contexts = [
    { tela: screen },
    { tela: 'PAINEL_GESTOR', from: '2026-08-01', to: '2026-11-01' },
    { tela: 'PAINEL_ADMIN' },
  ];

  for (const context of contexts) {
    const authorization = bearer('C02');
    const listing = await call(handler, '/ofertas?tela=' + context.tela, { authorization });
    assert.equal(listing.status, 200);
    assert.equal(calls.at(-1).url, upstreamBase.replace('/C01/', '/C02/') + '/ofertas?tela=' + context.tela);

    const contextual = await call(handler, '/ofertas/contextuais', {
      method: 'POST',
      body: JSON.stringify(context),
      authorization,
    });
    assert.equal(contextual.status, 200);
    const { url, options } = calls.at(-1);
    assert.equal(url, upstreamBase.replace('/C01/', '/C02/') + '/ofertas/contextuais');
    assert.equal(options.headers.Authorization, authorization);
    assert.deepEqual(JSON.parse(options.body), context);
  }

  assert.equal(calls.length, contexts.length * 2);
});

test('recusa janelas inadequadas e campos extras antes de encaminhar ofertas contextuais', async () => {
  const { handler, calls } = setup(() => Response.json({}));
  const manager = { tela: 'PAINEL_GESTOR', from: '2026-08-01', to: '2026-11-01' };
  const invalidBodies = [
    { tela: 'DESCONHECIDA' },
    { tela: screen, from: manager.from, to: manager.to },
    { tela: 'PAINEL_ADMIN', from: manager.from, to: manager.to },
    { tela: 'PAINEL_GESTOR' },
    { tela: 'PAINEL_GESTOR', from: manager.from },
    { ...manager, from: '2026-08-01T00:00:00' },
    { ...manager, from: '2026-02-30' },
    { ...manager, from: manager.to, to: manager.from },
    { ...manager, to: manager.from },
    { ...manager, inconclusivo: true },
    { tela: 'PAINEL_ADMIN', empresaId: 'C02' },
    { tela: screen, tema: 'qualquer' },
  ];

  for (const body of invalidBodies) {
    const result = await call(handler, '/ofertas/contextuais', {
      method: 'POST',
      body: JSON.stringify(body),
    });
    assert.equal(result.status, 400, JSON.stringify(body));
    assert.equal(result.body.code, 'INVALID_REQUEST');
  }

  const query = await call(handler, '/ofertas?tela=PAINEL_GESTOR&from=2026-08-01&to=2026-11-01');
  assert.equal(query.status, 400);
  assert.equal(query.body.code, 'INVALID_REQUEST');
  assert.equal(calls.length, 0);
});

test('preserva a chave de idempotência em reenvios do desafio', async () => {
  const evaluation = {
    resultado: 'APROVADO',
    criteriosAtendidos: ['DADO_FICTICIO'],
    criteriosNaoAtendidos: [],
    feedback: [],
    tentativasRestantes: 2,
  };
  const { handler, calls } = setup(() => Response.json(evaluation));

  for (let retry = 0; retry < 2; retry++) {
    const result = await call(handler, '/ofertas/' + offerId + '/desafio', {
      method: 'POST',
      headers: { 'idempotency-key': key },
      body: JSON.stringify({ texto: exercise }),
    });
    assert.equal(result.status, 200);
    assert.deepEqual(result.body, evaluation);
  }

  assert.equal(calls.length, 2);
  for (const { url, options } of calls) {
    assert.equal(url, upstreamBase + '/ofertas/' + offerId + '/desafio');
    assert.equal(options.headers['Idempotency-Key'], key);
    assert.deepEqual(JSON.parse(options.body), { texto: exercise });
  }
});

test('preserva 204 sem corpo em operações de progresso, dispensa e utilidade', async () => {
  const { handler, calls } = setup(() => new Response(null, { status: 204 }));

  for (const [operation, body] of [
    ['passos/TEORIA', undefined],
    ['dispensa', undefined],
    ['utilidade', JSON.stringify({ nota: 4 })],
  ]) {
    const result = await call(handler, '/ofertas/' + offerId + '/' + operation, {
      method: 'POST', body, headers: { 'idempotency-key': key },
    });
    assert.equal(result.status, 204);
    assert.equal(result.body, undefined);
    assert.equal(result.headers['Cache-Control'], 'no-store');
    assert.equal(calls.at(-1).options.body, body);
    assert.equal(calls.at(-1).options.headers['Idempotency-Key'], undefined);
  }
});

test('bloqueia rotas, métodos, parâmetros de escopo e corpo fora do contrato', async () => {
  const { handler, calls } = setup(() => Response.json({}));
  const requestCases = [
    ['/ofertas/geracao', { method: 'POST' }, 404],
    ['/ofertas/' + offerId + '/passos/EXTRA', { method: 'POST' }, 404],
    ['/ofertas/' + offerId, { method: 'DELETE' }, 405],
    ['/ofertas?tela=' + screen + '&empresaId=C02', {}, 400],
    ['/ofertas?tela=' + screen + '&tela=' + screen, {}, 400],
    ['/ofertas/' + offerId + '?funcionarioId=outro', {}, 400],
    ['/ofertas/pedidos', { method: 'POST', body: '{"codigoTecnica":"ML-P01","empresaId":"C02"}' }, 400],
    ['/ofertas/pedidos', { method: 'POST', body: '{' }, 400],
    ['/ofertas/pedidos', { method: 'POST', body: 'x'.repeat(65537) }, 413],
    ['/ofertas', { authorization: null }, 401],
    ['/ofertas', { authorization: 'Bearer malformado' }, 401],
    ['/ofertas', { authorization: bearer('..') }, 401],
  ];

  for (const [path, options, status] of requestCases) {
    assert.equal((await call(handler, path, options)).status, status, path);
  }
  assert.equal(calls.length, 0);
});

test('preserva autorização e conflito sem expor detalhes do backend', async () => {
  let status;
  let traceId;
  const detail = 'Resposta do desafio e dados internos';
  const backendTraceId = 'trace-aprendizado.392_01';
  const { handler } = setup(() => Response.json({ detail, texto: exercise, traceId: 'ignorar-corpo' }, {
    status,
    headers: traceId ? { 'X-Trace-Id': traceId } : undefined,
  }));
  for (const [responseStatus, expectedCode, responseTraceId] of [
    [403, 'FORBIDDEN'],
    [404, 'NOT_FOUND'],
    [409, 'CONFLICT', backendTraceId],
    [413, 'PAYLOAD_TOO_LARGE', 'detalhe/interno'],
    [422, 'INVALID_REQUEST', 'a'.repeat(101)],
    [503, 'UPSTREAM_UNAVAILABLE'],
    [500, 'DASHBOARD_ERROR'],
  ]) {
    status = responseStatus;
    traceId = responseTraceId;
    const result = await call(handler, '/ofertas/' + offerId + '/desafio', {
      method: 'POST', body: JSON.stringify({ texto: exercise }),
    });
    assert.equal(result.status, status === 500 ? 502 : status);
    assert.equal(result.body.code, expectedCode);
    assert.equal(result.body.traceId, status === 409 ? backendTraceId : undefined);
    assert.equal(JSON.stringify(result.body).includes(detail), false);
    assert.equal(JSON.stringify(result.body).includes(exercise), false);
  }
});

test('distingue indisponibilidade de uma resposta inválida do backend', async () => {
  const offline = setup(async () => { throw new Error('falha interna de conexão'); });
  const unavailable = await call(offline.handler, '/ofertas');
  assert.equal(unavailable.status, 503);
  assert.equal(unavailable.body.code, 'UPSTREAM_UNAVAILABLE');
  assert.equal(JSON.stringify(unavailable.body).includes('falha interna'), false);

  const invalid = setup(() => new Response('resposta interna inválida', { status: 200 }));
  const invalidResponse = await call(invalid.handler, '/ofertas');
  assert.equal(invalidResponse.status, 502);
  assert.equal(invalidResponse.body.code, 'DASHBOARD_ERROR');
  assert.equal(JSON.stringify(invalidResponse.body).includes('resposta interna'), false);
});
