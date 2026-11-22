import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createGetAiProfiles } from '../src/application/getAiProfiles.js';
import { createMetricsApiClient } from '../src/infrastructure/metricsApiClient.js';

const authorization = `Bearer head.${Buffer.from(JSON.stringify({ company_id: 'C01', sub: 'E1' })).toString('base64url')}.signature`;
const now = () => new Date('2026-08-01T00:00:00Z');
const VERSAO = 'sui376-eixos-2.0.0';
const ESCOPO = 'SYNTHETIC_DEMONSTRATION_ONLY';

function clienteCom(corpo) {
  return createMetricsApiClient({
    baseUrl: 'http://api.example',
    fetchImplementation: async () => Response.json(corpo),
  });
}

function grupo(profileId, profileCount, eligibleCount) {
  return {
    sample_decision: 'OK_FOR_DESCRIPTIVE_COMPANY_DISTRIBUTION',
    profile_id: profileId,
    profile_name: 'Perfil',
    eligible_count: eligibleCount,
    profile_count: profileCount,
    profile_share: profileCount / eligibleCount,
  };
}

test('encaminha o perfil pessoal da geração por eixos com as features dela', async () => {
  const resultado = {
    model_version: VERSAO, release_scope: ESCOPO, profile_status: 'ELIGIBLE',
    usage_evidence_band: 'FIVE_OR_MORE_REQUESTS', profile_id: 'ER',
    profile_name: 'pedidos mais longos; uso distribuído em mais dias',
    profile_instrument: 'Violoncelo',
    tokens_per_request_3m: 1356.5, distinct_tools_3m: null, success_rate_3m: null,
    active_days_3m: 21,
  };
  const query = createGetAiProfiles(clienteCom({
    company_id: 'C01', employee_id: 'E1', period: '2026-07-01', resultado,
  }), { now, mode: 'collaborator' });
  const retorno = await query({ searchParams: new URLSearchParams(), authorization });
  assert.equal(retorno.resultado.profile_id, 'ER');
  assert.equal(retorno.resultado.profile_instrument, 'Violoncelo');
  assert.equal(retorno.resultado.active_days_3m, 21);
  assert.equal(retorno.resultado.distinct_tools_3m, null);
});

test('recusa perfil por eixos que venha com as features da geração anterior', async () => {
  const resultado = {
    model_version: VERSAO, release_scope: ESCOPO, profile_status: 'ELIGIBLE',
    usage_evidence_band: 'FIVE_OR_MORE_REQUESTS', profile_id: 'BL', profile_name: 'Perfil',
    profile_instrument: 'Flauta',
    tokens_per_request_3m: 100, distinct_tools_3m: 3, success_rate_3m: 0.9, active_days_3m: 4,
  };
  const query = createGetAiProfiles(clienteCom({
    company_id: 'C01', employee_id: 'E1', period: '2026-07-01', resultado,
  }), { now, mode: 'collaborator' });
  await assert.rejects(query({ searchParams: new URLSearchParams(), authorization }), { status: 502 });
});

test('recusa perfil por eixos sem os dias ativos', async () => {
  const resultado = {
    model_version: VERSAO, release_scope: ESCOPO, profile_status: 'ELIGIBLE',
    usage_evidence_band: 'FIVE_OR_MORE_REQUESTS', profile_id: 'BR', profile_name: 'Perfil',
    profile_instrument: 'Violino',
    tokens_per_request_3m: 100, distinct_tools_3m: null, success_rate_3m: null, active_days_3m: null,
  };
  const query = createGetAiProfiles(clienteCom({
    company_id: 'C01', employee_id: 'E1', period: '2026-07-01', resultado,
  }), { now, mode: 'collaborator' });
  await assert.rejects(query({ searchParams: new URLSearchParams(), authorization }), { status: 502 });
});

test('encaminha a distribuição com os quatro perfis', async () => {
  const query = createGetAiProfiles(clienteCom({
    company_id: 'C01', department_id: 'D1', period: '2026-07-01',
    model_version: VERSAO, release_scope: ESCOPO,
    distribution: [grupo('BL', 56, 274), grupo('BR', 111, 274), grupo('EL', 44, 274), grupo('ER', 63, 274)],
  }), { now, mode: 'manager' });
  const retorno = await query({ searchParams: new URLSearchParams(), authorization });
  assert.equal(retorno.distribution.length, 4);
  assert.deepEqual(retorno.distribution.map((item) => item.profile_id), ['BL', 'BR', 'EL', 'ER']);
});

test('recusa distribuição que mistura as duas gerações', async () => {
  const query = createGetAiProfiles(clienteCom({
    company_id: 'C01', department_id: 'D1', period: '2026-07-01',
    model_version: VERSAO, release_scope: ESCOPO,
    distribution: [grupo('BL', 56, 274), grupo('P01', 111, 274), grupo('EL', 44, 274), grupo('ER', 63, 274)],
  }), { now, mode: 'manager' });
  await assert.rejects(query({ searchParams: new URLSearchParams(), authorization }), { status: 502 });
});

test('recusa distribuição por eixos com um perfil faltando', async () => {
  const query = createGetAiProfiles(clienteCom({
    company_id: 'C01', department_id: 'D1', period: '2026-07-01',
    model_version: VERSAO, release_scope: ESCOPO,
    distribution: [grupo('BL', 56, 274), grupo('BR', 111, 274), grupo('EL', 107, 274)],
  }), { now, mode: 'manager' });
  await assert.rejects(query({ searchParams: new URLSearchParams(), authorization }), { status: 502 });
});

test('aceita predominância abaixo de metade com quatro perfis, e recusa abaixo de um quarto', async () => {
  const majority = {
    status: 'DISPONIVEL', profile_id: 'BR', profile_name: 'Perfil', profile_share: 0.405,
    profile_count: 111, eligible_count: 274, rule_id: 'REVISAR_USO_EQUIPE',
    action: 'Revisar os hábitos de uso de IA com a equipe', rationale: 'Converse com a equipe.',
  };
  const corpo = {
    company_id: 'C01', department_id: 'D1', period: '2026-07-01',
    model_version: VERSAO, release_scope: ESCOPO,
    distribution: [grupo('BL', 56, 274), grupo('BR', 111, 274), grupo('EL', 44, 274), grupo('ER', 63, 274)],
    majority,
  };
  const query = createGetAiProfiles(clienteCom(corpo), { now, mode: 'manager' });
  const retorno = await query({ searchParams: new URLSearchParams(), authorization });
  assert.equal(retorno.majority.profile_id, 'BR');
  assert.equal(retorno.majority.profile_share, 0.405);

  majority.profile_share = 0.25;
  await assert.rejects(query({ searchParams: new URLSearchParams(), authorization }), { status: 502 });
});

test('a geração anterior continua válida sem os campos novos', async () => {
  const resultado = {
    model_version: 'sui376-kmeans-1.0.0', release_scope: ESCOPO, profile_status: 'ELIGIBLE',
    usage_evidence_band: 'FIVE_OR_MORE_REQUESTS', profile_id: 'P01',
    profile_name: 'mais tokens por requisição; menor diversidade de ferramentas',
    tokens_per_request_3m: 1356.5, distinct_tools_3m: 3, success_rate_3m: 0.96,
  };
  const query = createGetAiProfiles(clienteCom({
    company_id: 'C01', employee_id: 'E1', period: '2026-07-01', resultado,
  }), { now, mode: 'collaborator' });
  const retorno = await query({ searchParams: new URLSearchParams(), authorization });
  assert.deepEqual(retorno.resultado, resultado);
});

test('encaminha as fronteiras dos eixos e recusa fronteira inválida ou fora da geração por eixos', async () => {
  const base = {
    model_version: VERSAO, release_scope: ESCOPO, profile_status: 'ELIGIBLE',
    usage_evidence_band: 'FIVE_OR_MORE_REQUESTS', profile_id: 'ER',
    profile_name: 'pedidos mais longos; uso distribuído em mais dias', profile_instrument: 'Violoncelo',
    tokens_per_request_3m: 730, distinct_tools_3m: null, success_rate_3m: null, active_days_3m: 52,
    tokens_per_request_3m_boundary: 717.78, active_days_3m_boundary: 43.55,
  };
  const consulta = (resultado) => createGetAiProfiles(clienteCom({
    company_id: 'C01', employee_id: 'E1', period: '2026-07-01', resultado,
  }), { now, mode: 'collaborator' })({ searchParams: new URLSearchParams(), authorization });

  const retorno = await consulta(base);
  assert.equal(retorno.resultado.tokens_per_request_3m_boundary, 717.78);
  assert.equal(retorno.resultado.active_days_3m_boundary, 43.55);
  assert.equal((await consulta({ ...base, active_days_3m_boundary: null })).resultado.active_days_3m_boundary, null);

  await assert.rejects(consulta({ ...base, tokens_per_request_3m_boundary: -1 }), { status: 502 });
  await assert.rejects(consulta({ ...base, active_days_3m_boundary: 'muito' }), { status: 502 });
  await assert.rejects(consulta({
    model_version: VERSAO, release_scope: ESCOPO, profile_status: 'INSUFFICIENT_HISTORY',
    usage_evidence_band: 'ONE_REQUEST', profile_id: null, profile_name: null,
    tokens_per_request_3m: null, distinct_tools_3m: null, success_rate_3m: null,
    tokens_per_request_3m_boundary: 717.78,
  }), { status: 502 });
});
