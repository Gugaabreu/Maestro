import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createMetricsApiClient, MetricsApiResponseError } from '../src/infrastructure/metricsApiClient.js';
import { createRequestHandler } from '../src/server.js';
import { createRecurrenceSimulation, RankingRequestError } from '../src/application/getRanking.js';

const auth = `Bearer e30.${Buffer.from(JSON.stringify({ company_id: 'C01' })).toString('base64url')}.test`;
const id = 'a'.repeat(64);
const period = '2026-07-01';
const base = '/api/bff/dashboards/company-admin/recurrence-opportunities';
const scope = {
  empresaId: 'C01', periodo: { inicioInclusivo: '2026-07-01T00:00:00Z', fimExclusivo: '2026-08-01T00:00:00Z' },
  fonte: 'AI_USAGE_LOGS', versaoRegra: 'recorrencia-contexto-v2', minimoChamadas: 10, origemLimiar: 'PADRAO',
  cobertura: { chamadasElegiveis: 12, chamadasContextualizadas: 10 },
};
const evidence = { registrosConsolidados: 2, ferramentaPredominante: 'Ferramenta', modeloPredominante: 'Modelo',
  departamentos: 'Operações', pessoas: { quantidade: 5, estado: 'DISPONIVEL' },
  tokensEntradaMediosPorChamada: 10, tokensSaidaMediosPorChamada: 5 };
const cost = { valorUsd: null, estadoEconomico: 'PRECOS_OU_TOKENS_INCOMPLETOS' };
const summary = { contextoId: id, titulo: 'Contexto recorrente de uso de IA', chamadas: 10, evidencias: evidence, custoEstimado: cost };
const list = { ...scope, estado: 'OPORTUNIDADE_DISPONIVEL', oportunidades: [summary] };
const detail = {
  ...summary, proposta: { tipo: 'SKILL_CORPORATIVA', acao: 'Avaliar' },
  justificativa: 'Limiar atingido', limitacoes: ['Revisão humana'],
};

function client(fetchImplementation) {
  return createMetricsApiClient({ baseUrl: 'http://backend:8080', fetchImplementation });
}

async function call(handler, url, authorization = auth) {
  const response = { writeHead(status) { this.status = status; }, end(body) { this.body = JSON.parse(body); } };
  await handler({ url, method: 'GET', headers: { authorization } }, response);
  return response;
}

test('lista e detalhe encaminham o período e o bearer e projetam só os campos públicos', async () => {
  const api = client(async (url, options) => {
    assert.equal(options.headers.Authorization, auth);
    assert.equal(url.search, `?period=${period}`);
    if (url.pathname.endsWith(id)) {
      assert.equal(url.pathname, `/api/v1/empresas/C01/oportunidades-recorrencia/${id}`);
      return Response.json({
        ...scope, oportunidade: { ...detail, prompt: 'privado', evidencias: { ...detail.evidencias, employeeId: 'privado' } },
      });
    }
    assert.equal(url.pathname, '/api/v1/empresas/C01/oportunidades-recorrencia');
    return Response.json({ ...list, oportunidades: [{ ...summary, aplicacao: 'privado' }] });
  });
  const handler = createRequestHandler({ metricsApi: api });
  assert.deepEqual((await call(handler, `${base}?period=${period}`)).body, list);
  assert.deepEqual((await call(handler, `${base}/${id}?period=${period}`)).body, { ...scope, oportunidade: detail });
});

test('distingue lista vazia de falha do backend e preserva autorização e detalhe ausente', async () => {
  for (const estado of ['DADOS_INSUFICIENTES', 'NENHUMA_OPORTUNIDADE']) {
    const api = client(async () => Response.json({ ...scope, estado, oportunidades: [] }));
    assert.equal((await api.getRecurrenceOpportunities({ authorization: auth })).estado, estado);
  }
  for (const status of [403, 404, 503]) {
    const api = client(async () => new Response('mensagem privada', { status }));
    const result = await call(createRequestHandler({ metricsApi: api }), `${base}/${id}`);
    assert.equal(result.status, status);
    assert.equal(JSON.stringify(result.body).includes('mensagem privada'), false);
  }
  const wrongCompany = client(async () => Response.json({ ...list, empresaId: 'C02' }));
  await assert.rejects(wrongCompany.getRecurrenceOpportunities({ authorization: auth }),
    (error) => error instanceof MetricsApiResponseError && error.status === 502);
});

test('rejeita parâmetros extras, contexto malformado e ausência de autenticação', async () => {
  const handler = createRequestHandler({ metricsApi: client(() => assert.fail('backend não deve ser chamado')) });
  assert.equal((await call(handler, base, null)).status, 401);
  assert.equal((await call(handler, `${base}?empresaId=C02`)).status, 400);
  assert.equal((await call(handler, `${base}?period=${period}&period=${period}`)).status, 400);
  assert.equal((await call(handler, `${base}/contexto-invalido`)).status, 400);
});

test('encaminha configuração e simulação do limiar pela API única de oportunidades', async () => {
  const api = client(async (url, options) => {
    assert.equal(options.headers.Authorization, auth);
    if (url.pathname.endsWith('/ranking/recurrence-settings')) {
      if (options.method === 'GET') return Response.json({ minimoChamadas: 10,
        custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null, configurado: false });
      assert.equal(options.method, 'PUT');
      assert.deepEqual(JSON.parse(options.body), { minimoChamadas: 12,
        custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null });
      return Response.json({ minimoChamadas: 12, custoCriacaoSolucaoUsd: null,
        reducaoEsperadaPercentual: null, configurado: true });
    }
    assert.equal(url.pathname.endsWith('/simulacao'), true);
    assert.equal(url.search, '?period=2026-07-01');
    assert.equal(options.method, 'POST');
    assert.deepEqual(JSON.parse(options.body), { minimoChamadas: 12,
      custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null });
    return Response.json({ periodo: scope.periodo, minimoChamadas: 12, contextosAtivados: 1,
      chamadasNosContextos: 12, custoAtualEstimadoUsd: null, reducaoPotencialUsd: null,
      custoCriacaoTotalUsd: null, saldoEstimadoUsd: null, estadoEconomico: 'PREMISSAS_INCOMPLETAS' });
  });
  assert.equal((await api.getRecurrenceSettings({ authorization: auth })).configurado, false);
  assert.equal((await api.saveRecurrenceSettings({ authorization: auth, settings: { minimoChamadas: 12,
    custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null } })).minimoChamadas, 12);
  assert.equal((await api.simulateRecurrence({ authorization: auth, period, minimoChamadas: 12,
    custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null })).contextosAtivados, 1);
});

test('explica o máximo de limiar definido pelo contrato', async () => {
  const recurrenceSimulation = createRecurrenceSimulation({ simulateRecurrence: async () => assert.fail('não deve chamar a API') });
  await assert.rejects(
    recurrenceSimulation({
      method: 'POST', authorization: auth,
      searchParams: new URLSearchParams({ period }),
      body: { minimoChamadas: 100001, custoCriacaoSolucaoUsd: null, reducaoEsperadaPercentual: null },
    }),
    (error) => error instanceof RankingRequestError && error.message === 'Informe um limite entre 1 e 100.000 chamadas.',
  );
});
