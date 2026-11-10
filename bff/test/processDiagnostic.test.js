import assert from 'node:assert/strict';
import { once } from 'node:events';
import { test } from 'node:test';
import { createMetricsApiClient } from '../src/infrastructure/metricsApiClient.js';
import { createServer } from '../src/server.js';

const token = 'Bearer a.' + Buffer.from(JSON.stringify({ sub: 'E1', company_id: 'C05' })).toString('base64url') + '.b';
const path = '/api/bff/dashboards/company-admin/process-opportunities';
const fonte = { tipo: 'SYNTHETIC_DEMONSTRATION', versao: '1.1.0', sha256Eventos: 'a'.repeat(64),
  versaoRegras: 'sui379-diagnostico-1.0.0', minimoCasos: 10 };

test('deriva empresa da sessão, rejeita filtros e remove dados brutos da resposta do piloto', async (t) => {
  let company = 'C05';
  let status = 200;
  const api = createMetricsApiClient({ baseUrl: 'http://backend.example', fetchImplementation: async (url, options) => {
    assert.equal(url.pathname, '/api/v1/empresas/C05/processos/PROC-001/diagnostico');
    assert.equal(url.search, '');
    assert.equal(options.headers.Authorization, token);
    return Response.json({
      empresaId: company, processoId: 'PROC-001', processo: 'Processo sintético',
      estado: 'REPETICAO_PARCIAL_COM_EXCECOES', fonte, eventosBrutos: ['interno'],
      evidencias: { casos: 20, casosComSequenciaValida: 20, casosComDuracaoValida: 20, eventosIncompletos: 0,
        atividadeRecorrente: 'Analisar', casosComRepeticao: 8, casosComRotaExcepcional: 4, casosComDuplaConferencia: 0,
        variantes: [{ casos: 20, etapas: [{ atividade: 'Analisar', papel: 'ANALISTA', caseId: 'CASE-001' }] }] },
      proposta: { acao: 'Revisar triagem', hipotese: 'Premissa', experimento: 'Revisar casos', metrica: 'Proporção',
        restricao: 'Aprovação humana' },
    }, { status });
  } });
  const server = createServer({ metricsApi: api }).listen(0, '127.0.0.1');
  t.after(() => server.close());
  await once(server, 'listening');
  const url = 'http://127.0.0.1:' + server.address().port + path;
  const options = { headers: { Authorization: token } };
  assert.equal((await fetch(url)).status, 401);
  assert.equal((await fetch(url + '?companyId=C01', options)).status, 400);
  const ok = await fetch(url, options);
  assert.equal(ok.headers.get('cache-control'), 'no-store');
  const resultado = await ok.json();
  assert.equal(resultado.evidencias.casosComRotaExcepcional, 4);
  assert.equal(resultado.eventosBrutos, undefined);
  assert.equal(resultado.evidencias.variantes[0].etapas[0].caseId, undefined);
  company = 'C01';
  assert.equal((await fetch(url, options)).status, 502);
  status = 403;
  assert.equal((await fetch(url, options)).status, 403);
  status = 404;
  const inactive = await fetch(url, options);
  assert.equal(inactive.status, 404);
  assert.equal((await inactive.json()).code, 'NOT_FOUND');
  status = 500;
  assert.equal((await fetch(url, options)).status, 502);
});
