import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createGetAiProfiles } from '../src/application/getAiProfiles.js';
import { createMetricsApiClient } from '../src/infrastructure/metricsApiClient.js';

const authorization = `Bearer a.${Buffer.from(JSON.stringify({ sub: 'E1', company_id: 'C01' })).toString('base64url')}.b`;
const now = () => new Date('2026-08-01T00:00:00Z');
const scope = { company_id: 'C01', period: '2026-07-01' };

test('consulta recomendações pessoais no mês do painel e recusa resultado de outro colaborador', async () => {
  let employee = 'E1';
  const api = createMetricsApiClient({
    baseUrl: 'http://backend.example',
    fetchImplementation: async (url, options) => {
      assert.equal(url.pathname, '/api/v1/empresas/C01/recomendacoes-ia/me');
      assert.equal(url.searchParams.get('period'), '2026-07-01');
      assert.equal(options.headers.Authorization, authorization);
      return Response.json({ ...scope, employee_id: employee, estado_ml: 'INDISPONIVEL', acoes: [] });
    },
  });
  const query = createGetAiProfiles(api, { now, mode: 'collaborator', recommendations: true });
  const input = { searchParams: new URLSearchParams(), authorization };
  assert.equal((await query(input)).estado_ml, 'INDISPONIVEL');
  employee = 'E2';
  await assert.rejects(query(input), { status: 502 });
  await assert.rejects(query({ ...input, searchParams: new URLSearchParams('employeeId=E2') }), { status: 400 });
});

test('sugestão financeira é preservada só no agregado empresarial e os campos internos são omitidos', async () => {
  const acao = {
    origem: 'DETERMINISTICA', regra_id: 'REVISAR_FATURAMENTO_SEM_MODELO', regra_versao: 'sui315-piloto-1.0.0',
    prioridade: 1, profile_id: null, model_version: null, acao: 'Revisar atribuição', justificativa: 'Há faturas sem modelo',
    limitacao: 'Dados empresariais', evidencias: [{
      chave: 'MET-08', fonte: 'ai_billing', valor: 10, unidade: 'PERCENTUAL_CUSTO_SEM_MODELO', versao: '1.0-rc7',
      cobertura: { total: 10, comDadosObrigatorios: 10, percentual: 100, completa: true, observacao: 'USD' },
    }],
  };
  let body = { ...scope, estado_ml: 'INDISPONIVEL', estado_finops: 'CONCLUSIVO', acoes: [acao], referenciaSemMl: ['interno'] };
  const api = createMetricsApiClient({ baseUrl: 'http://backend.example', fetchImplementation: async () => Response.json(body) });
  const input = { searchParams: new URLSearchParams(), authorization };
  const admin = createGetAiProfiles(api, { now, mode: 'company-admin', recommendations: true });
  assert.deepEqual((await admin(input)).acoes, [acao]);
  assert.equal((await admin(input)).referenciaSemMl, undefined);
  body = { ...scope, department_id: 'D1', estado_ml: 'INDISPONIVEL', acoes: [acao] };
  const gestor = createGetAiProfiles(api, { now, mode: 'manager', recommendations: true });
  await assert.rejects(gestor(input), { status: 502 });
});

test('mantém o tamanho da amostra apenas quando é publicável no recorte agregado', async () => {
  let size = 30;
  const api = createMetricsApiClient({
    baseUrl: 'http://backend.example',
    fetchImplementation: async () => Response.json({ ...scope, department_id: 'D1', estado_ml: 'DISPONIVEL', acoes: [{
      origem: 'ML', regra_id: 'REVISAR_ADOCAO_AGREGADA', regra_versao: 'sui315-piloto-1.0.1',
      prioridade: 1, profile_id: null, model_version: 'sui376-kmeans-1.0.0', acao: 'Revisar adoção',
      justificativa: 'Distribuição autorizada', limitacao: 'Demonstração sintética', evidencias: [{
        chave: 'eligible_count', fonte: 'SUI-377', valor: size, unidade: 'COLABORADORES',
        versao: 'sui376-kmeans-1.0.0', cobertura: null,
      }],
    }] }),
  });
  const gestor = createGetAiProfiles(api, { now, mode: 'manager', recommendations: true });
  const input = { searchParams: new URLSearchParams(), authorization };
  assert.equal((await gestor(input)).acoes[0].evidencias[0].valor, 30);
  size = 29;
  await assert.rejects(gestor(input), { status: 502 });
});
