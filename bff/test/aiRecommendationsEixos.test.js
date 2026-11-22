import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createGetAiProfiles } from '../src/application/getAiProfiles.js';
import { createMetricsApiClient } from '../src/infrastructure/metricsApiClient.js';

const authorization = `Bearer a.${Buffer.from(JSON.stringify({ sub: 'E1', company_id: 'C01' })).toString('base64url')}.b`;
const now = () => new Date('2026-08-01T00:00:00Z');
const scope = { company_id: 'C01', period: '2026-07-01' };
const versao = 'sui376-eixos-2.0.0';
const input = { searchParams: new URLSearchParams(), authorization };

function evidencia(chave, valor, unidade) {
  return { chave, fonte: 'SUI-377', valor, unidade, versao, cobertura: null };
}

function acaoPessoal(profileId, evidencias) {
  return {
    origem: 'ML', regra_id: 'REVISAR_USO_PROPRIO', regra_versao: 'sui315-piloto-1.0.1', prioridade: 1,
    profile_id: profileId, model_version: versao, acao: 'Revisar seus hábitos de uso de IA',
    justificativa: 'Use os indicadores da janela.', limitacao: 'Demonstração sintética.', evidencias,
  };
}

function consultaPessoal(acao) {
  const api = createMetricsApiClient({
    baseUrl: 'http://backend.example',
    fetchImplementation: async () => Response.json({ ...scope, employee_id: 'E1', estado_ml: 'DISPONIVEL', acoes: [acao] }),
  });
  return createGetAiProfiles(api, { now, mode: 'collaborator', recommendations: true })(input);
}

function consultaEmpresa(evidencias) {
  const api = createMetricsApiClient({
    baseUrl: 'http://backend.example',
    fetchImplementation: async () => Response.json({ ...scope, estado_ml: 'DISPONIVEL', acoes: [{
      origem: 'ML', regra_id: 'REVISAR_ADOCAO_AGREGADA', regra_versao: 'sui315-piloto-1.0.1', prioridade: 1,
      profile_id: null, model_version: versao, acao: 'Revisar adoção', justificativa: 'Distribuição autorizada',
      limitacao: 'Demonstração sintética', evidencias,
    }] }),
  });
  return createGetAiProfiles(api, { now, mode: 'company-admin', recommendations: true })(input);
}

const basePessoal = [
  evidencia('usage_evidence_band', 'FIVE_OR_MORE_REQUESTS', null),
  evidencia('tokens_per_request_3m', 850, 'TOKENS_POR_CHAMADA'),
];

test('aceita recomendação pessoal de cada perfil por eixos com dias ativos como evidência', async () => {
  for (const perfil of ['BL', 'BR', 'EL', 'ER']) {
    const acao = acaoPessoal(perfil, [...basePessoal, evidencia('active_days_3m', 14, 'DIAS')]);
    const resposta = await consultaPessoal(acao);
    assert.equal(resposta.acoes[0].profile_id, perfil);
    assert.deepEqual(resposta.acoes[0].evidencias.map((item) => item.chave),
      ['usage_evidence_band', 'tokens_per_request_3m', 'active_days_3m']);
  }
});

test('recusa misturar features das duas gerações na recomendação pessoal', async () => {
  await assert.rejects(consultaPessoal(acaoPessoal('ER', [...basePessoal, evidencia('distinct_tools_3m', 3, 'FERRAMENTAS')])),
    { status: 502 });
  await assert.rejects(consultaPessoal(acaoPessoal('P01', [...basePessoal, evidencia('active_days_3m', 14, 'DIAS')])),
    { status: 502 });
  await assert.rejects(consultaPessoal(acaoPessoal('XX', basePessoal)), { status: 502 });
});

test('aceita a participação dos quatro perfis no agregado e recusa perfil de outra geração', async () => {
  const participacoes = [['BL', 0.4], ['BR', 0.2], ['EL', 0.25], ['ER', 0.15]]
    .map(([id, valor]) => evidencia(`profile_share_${id}`, valor, 'PROPORCAO'));
  const resposta = await consultaEmpresa([evidencia('eligible_count', 40, 'COLABORADORES'), ...participacoes]);
  assert.equal(resposta.acoes[0].evidencias.length, 5);

  await assert.rejects(consultaEmpresa([evidencia('eligible_count', 40, 'COLABORADORES'), ...participacoes,
    evidencia('profile_share_P01', 0.1, 'PROPORCAO')]), { status: 502 });
});
