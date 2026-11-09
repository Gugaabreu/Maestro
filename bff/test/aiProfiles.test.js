import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createGetAiProfiles } from '../src/application/getAiProfiles.js';
import { createMetricsApiClient } from '../src/infrastructure/metricsApiClient.js';

const authorization = `Bearer head.${Buffer.from(JSON.stringify({ company_id: 'C01' })).toString('base64url')}.signature`;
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
        distribution: [{
          sample_decision: 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION', profile_id: 'P01', profile_name: 'Perfil',
          eligible_count: 30, profile_count: 30, profile_share: 1, employee_id: 'privado',
        }],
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

test('preserva o resultado pessoal nulo e rejeita uma resposta de outra empresa', async () => {
  let company = 'C01';
  const api = createMetricsApiClient({
    baseUrl: 'http://api.example',
    fetchImplementation: async (url) => {
      assert.equal(url.pathname, '/api/v1/empresas/C01/perfis-ia/me');
      return Response.json({ company_id: company, employee_id: 'E1', period: '2026-07-01', resultado: null });
    },
  });
  const query = createGetAiProfiles(api, { now, mode: 'collaborator' });
  const input = { searchParams: new URLSearchParams(), authorization };
  assert.equal((await query(input)).resultado, null);
  company = 'C02';
  await assert.rejects(query(input), { status: 502 });
});
