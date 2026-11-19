import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createGetAiProfiles } from '../src/application/getAiProfiles.js';
import { createMetricsApiClient } from '../src/infrastructure/metricsApiClient.js';

const authorization = `Bearer head.${Buffer.from(JSON.stringify({ company_id: 'C01', sub: 'E1' })).toString('base64url')}.signature`;
const now = () => new Date('2026-08-01T00:00:00Z');

test('usa o mês completo e recusa seletores de empresa, pessoa e departamento em sessão de tenant', async () => {
  const calls = [];
  const query = createGetAiProfiles({ getAiProfiles: (args) => calls.push(args) }, { now, mode: 'manager' });
  for (const filters of ['companyId=C02', 'employeeId=alguem', 'departmentId=outro', 'period=a&period=b']) {
    await assert.rejects(query({ searchParams: new URLSearchParams(filters), authorization }), { status: 400 });
  }
  await query({ searchParams: new URLSearchParams(), authorization });
  assert.deepEqual(calls, [{ authorization, companyId: null, period: '2026-07-01', own: false }]);
});

test('encaminha Bearer e período e remove campos individuais ou internos do agregado', async () => {
  const api = createMetricsApiClient({
    baseUrl: 'http://api.example',
    fetchImplementation: async (url, options) => {
      assert.equal(url.pathname, '/api/v1/empresas/C01/perfis-ia/distribuicao');
      assert.equal(url.searchParams.get('period'), '2026-07-01');
      assert.equal(options.headers.Authorization, authorization);
      return Response.json({
        company_id: 'C01', department_id: 'D1', period: '2026-07-01',
        model_version: 'sui376-kmeans-1.0.0', release_scope: 'SYNTHETIC_DEMONSTRATION_ONLY',
        distribution: [
          { sample_decision: 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION', profile_id: 'P01', profile_name: 'Perfil',
            eligible_count: 30, profile_count: 30, profile_share: 1, employee_id: 'privado' },
          { sample_decision: 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION', profile_id: 'P02', profile_name: 'Perfil',
            eligible_count: 30, profile_count: 0, profile_share: 0 },
        ],
        prompt: 'privado',
      });
    },
  });
  const query = createGetAiProfiles(api, { now, mode: 'manager' });
  const result = await query({ searchParams: new URLSearchParams(), authorization });
  assert.equal(result.department_id, 'D1');
  assert.equal(result.distribution[0].eligible_count, 30);
  assert.doesNotMatch(JSON.stringify(result), /employee_id|prompt|privado/);
});

test('preserva a ausência e rejeita resposta de outro colaborador, inclusive na própria empresa', async () => {
  let company = 'C01';
  let employee = 'E1';
  const api = createMetricsApiClient({
    baseUrl: 'http://api.example',
    fetchImplementation: async (url) => {
      assert.equal(url.pathname, '/api/v1/empresas/C01/perfis-ia/me');
      return Response.json({ company_id: company, employee_id: employee, period: '2026-07-01', resultado: null });
    },
  });
  const query = createGetAiProfiles(api, { now, mode: 'collaborator' });
  const input = { searchParams: new URLSearchParams(), authorization };
  assert.equal((await query(input)).resultado, null);
  employee = 'OUTRO';
  await assert.rejects(query(input), { status: 502 });
  employee = 'E1';
  company = 'C02';
  await assert.rejects(query(input), { status: 502 });
});

test('aceita supressão sem contagens e recusa contagens indevidas ou amostra publicável abaixo de 30', async () => {
  const suppressed = {
    sample_decision: 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION',
    profile_id: null, profile_name: null, eligible_count: null, profile_count: null, profile_share: null,
  };
  let distribution = [suppressed];
  const api = createMetricsApiClient({
    baseUrl: 'http://api.example',
    fetchImplementation: async () => Response.json({
      company_id: 'C01', period: '2026-07-01', model_version: 'sui376-kmeans-1.0.0',
      release_scope: 'SYNTHETIC_DEMONSTRATION_ONLY', distribution,
    }),
  });
  const query = createGetAiProfiles(api, { now, mode: 'manager' });
  const input = { searchParams: new URLSearchParams(), authorization };
  assert.deepEqual((await query(input)).distribution, [suppressed]);
  distribution = [{ ...suppressed, eligible_count: 2 }];
  await assert.rejects(query(input), { status: 502 });
  distribution = ['P01', 'P02'].map((profile_id) => ({
    sample_decision: 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION', profile_id, profile_name: 'Perfil',
    eligible_count: 2, profile_count: 1, profile_share: 0.5,
  }));
  await assert.rejects(query(input), { status: 502 });
});

test('encaminha apenas o perfil predominante do departamento mesmo com distribuição suprimida', async () => {
  const majority = {
    status: 'DISPONIVEL', profile_id: 'P02', profile_name: 'menos tokens por requisição; maior diversidade de ferramentas',
    profile_share: 0.9375, profile_count: 15, eligible_count: 16, rule_id: 'REVISAR_USO_EQUIPE',
    action: 'Revisar os hábitos de uso de IA com a equipe', rationale: 'Converse com a equipe.',
    employee_id: 'privado',
  };
  const api = createMetricsApiClient({
    baseUrl: 'http://api.example',
    fetchImplementation: async () => Response.json({
      company_id: 'C01', department_id: 'D1', period: '2026-07-01',
      model_version: 'sui376-kmeans-1.0.0', release_scope: 'SYNTHETIC_DEMONSTRATION_ONLY',
      distribution: [{ sample_decision: 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION',
        profile_id: null, profile_name: null, eligible_count: null, profile_count: null, profile_share: null }],
      majority,
    }),
  });
  const query = createGetAiProfiles(api, { now, mode: 'manager' });
  const result = await query({ searchParams: new URLSearchParams(), authorization });
  assert.equal(result.majority.profile_id, 'P02');
  assert.equal(result.majority.profile_share, 0.9375);
  assert.doesNotMatch(JSON.stringify(result), /employee_id|privado/);
  majority.profile_share = 0.5;
  await assert.rejects(query({ searchParams: new URLSearchParams(), authorization }), { status: 502 });
});

test('recusa características pessoais devolvidas para um snapshot inelegível', async () => {
  const resultado = {
    model_version: 'sui376-kmeans-1.0.0', release_scope: 'SYNTHETIC_DEMONSTRATION_ONLY',
    profile_status: 'INSUFFICIENT_HISTORY', usage_evidence_band: 'ONE_REQUEST',
    profile_id: null, profile_name: null, tokens_per_request_3m: null, distinct_tools_3m: null, success_rate_3m: null,
  };
  const api = createMetricsApiClient({
    baseUrl: 'http://api.example',
    fetchImplementation: async () => Response.json({
      company_id: 'C01', employee_id: 'E1', period: '2026-07-01', resultado,
    }),
  });
  const query = createGetAiProfiles(api, { now, mode: 'collaborator' });
  const input = { searchParams: new URLSearchParams(), authorization };
  assert.deepEqual((await query(input)).resultado, resultado);
  resultado.tokens_per_request_3m = 0;
  await assert.rejects(query(input), { status: 502 });
});
