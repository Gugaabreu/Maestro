import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createRequestHandler } from '../src/server.js';

async function request(handler, method, url, { authorization, body } = {}) {
  const response = { status: null, headers: null, body: null };
  const chunks = body === undefined ? [] : [Buffer.from(JSON.stringify(body))];
  await handler(
    {
      method,
      url,
      headers: { authorization },
      async *[Symbol.asyncIterator]() { yield* chunks; },
    },
    {
      writeHead(status, headers) { response.status = status; response.headers = headers; },
      end(rawBody) { response.body = rawBody ? JSON.parse(rawBody) : null; },
    },
  );
  return response;
}

test('encaminha listagem de empresas com o bearer token recebido', async () => {
  const calls = [];
  const handler = createRequestHandler({
    organizationApi: { request: async (input) => {
      calls.push(input);
      return { status: 200, body: [{ id: 'EMP-1', nome: 'Empresa Teste' }] };
    } },
  });

  const response = await request(handler, 'GET', '/api/bff/admin/companies', {
    authorization: 'Bearer token-moderador',
  });

  assert.equal(response.status, 200);
  assert.deepEqual(response.body, [{ id: 'EMP-1', nome: 'Empresa Teste' }]);
  assert.deepEqual(calls[0], {
    method: 'GET', companyId: undefined, body: undefined, authorization: 'Bearer token-moderador',
  });
});

test('rejeita operação administrativa sem autenticação e não chama a API', async () => {
  let called = false;
  const handler = createRequestHandler({ organizationApi: { request: async () => { called = true; } } });

  const response = await request(handler, 'GET', '/api/bff/admin/companies');

  assert.equal(response.status, 401);
  assert.equal(response.body.code, 'UNAUTHORIZED');
  assert.equal(called, false);
});

test('não permite anexar filtros de escopo arbitrários à listagem', async () => {
  let called = false;
  const handler = createRequestHandler({ organizationApi: { request: async () => { called = true; } } });

  const response = await request(handler, 'GET', '/api/bff/admin/companies?empresaId=EMP-OUTRA', {
    authorization: 'Bearer token-moderador',
  });

  assert.equal(response.status, 400);
  assert.equal(response.body.code, 'INVALID_REQUEST');
  assert.equal(called, false);
});

test('encaminha exclusão e preserva a resposta sem conteúdo do backend', async () => {
  let call;
  const handler = createRequestHandler({
    organizationApi: { request: async (input) => { call = input; return { status: 204, body: null }; } },
  });

  const response = await request(handler, 'DELETE', '/api/bff/admin/companies/EMP-1', {
    authorization: 'Bearer token-moderador',
  });

  assert.equal(response.status, 204);
  assert.equal(response.body, null);
  assert.equal(call.companyId, 'EMP-1');
  assert.equal(call.authorization, 'Bearer token-moderador');
});

test('encaminha consultas de pessoas pelo caminho administrativo fixo e preserva filtros permitidos', async () => {
  let call;
  const handler = createRequestHandler({
    organizationApi: { requestAdmin: async (input) => {
      call = input;
      return { status: 200, body: { itens: [], total: 0 } };
    } },
  });

  const response = await request(handler, 'GET', '/api/bff/admin/people?pagina=0&tamanho=20&empresa=EMP-1&perfil=COLLABORATOR', {
    authorization: 'Bearer token-moderador',
  });

  assert.equal(response.status, 200);
  assert.equal(call.path, '/api/v1/admin/pessoas');
  assert.equal(call.search, 'pagina=0&tamanho=20&empresa=EMP-1&perfil=COLLABORATOR');
  assert.equal(call.authorization, 'Bearer token-moderador');
});

test('rejeita rota arbitrária e filtros desconhecidos antes de encaminhar', async () => {
  let called = false;
  const handler = createRequestHandler({ organizationApi: { requestAdmin: async () => { called = true; } } });

  const badRoute = await request(handler, 'GET', '/api/bff/admin/people/../secrets', {
    authorization: 'Bearer token-moderador',
  });
  const badFilter = await request(handler, 'GET', '/api/bff/admin/departments?tenant=EMP-OUTRA', {
    authorization: 'Bearer token-moderador',
  });

  assert.equal(badRoute.status, 404);
  assert.equal(badFilter.status, 400);
  assert.equal(called, false);
});

test('impede misturar duas empresas na mesma visão administrativa', async () => {
  let called = false;
  const handler = createRequestHandler({ organizationApi: { requestAdmin: async () => { called = true; } } });

  const response = await request(handler, 'GET', '/api/bff/admin/people?empresa=EMP-1&empresa=EMP-2&pagina=0&tamanho=20', {
    authorization: 'Bearer token-moderador',
  });

  assert.equal(response.status, 400);
  assert.equal(response.body.code, 'INVALID_REQUEST');
  assert.equal(called, false);
});
