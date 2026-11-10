import { useEffect, useState } from 'react';
import type { ProfileDashboard } from '../../services/aiProfiles';
import { getAiRecommendations, type AiRecommendation, type AiRecommendations } from '../../services/aiRecommendations';

const numbers = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
const labels: Record<string, string> = {
  usage_evidence_band: 'Volume observado',
  tokens_per_request_3m: 'Tokens por chamada',
  distinct_tools_3m: 'Ferramentas distintas',
  success_rate_3m: 'Sucesso técnico',
  eligible_count: 'Colaboradores elegíveis na amostra',
  profile_share_P01: 'Participação do perfil P01',
  profile_share_P02: 'Participação do perfil P02',
  'MET-08': 'Faturamento sem modelo identificado',
};

export function AiRecommendationsPanel({ mode, companyId, month }: {
  mode: ProfileDashboard; companyId: string; month: string;
}) {
  const [result, setResult] = useState<AiRecommendations | null>();
  useEffect(() => {
    const controller = new AbortController();
    getAiRecommendations(mode, companyId, month, controller.signal)
      .then(data => { if (!controller.signal.aborted) setResult(data); })
      .catch(() => { if (!controller.signal.aborted) setResult(null); });
    return () => controller.abort();
  }, [mode, companyId, month]);

  return <section className="mt-5 border-t border-slate-200 pt-4" aria-label="Próximas ações sugeridas">
    <h3 className="font-semibold text-maestro-navy">Próximas ações sugeridas</h3>
    {result === undefined ? <p className="mt-2 text-sm text-slate-500">Carregando sugestões…</p> : null}
    {result === null || result?.estado_ml === 'INDISPONIVEL' ?
      <p className="mt-2 text-sm text-slate-600">Sugestões personalizadas indisponíveis para esta janela.</p> : null}
    {result?.estado_ml === 'SEM_ACAO_ELEGIVEL' ?
      <p className="mt-2 text-sm text-slate-600">Nenhuma ação personalizada elegível nesta janela.</p> : null}
    {result?.estado_finops === 'INCONCLUSIVO' ?
      <p className="mt-2 text-sm text-slate-600">Evidência financeira insuficiente para sugerir uma revisão de custos.</p> : null}
    {result?.acoes.length ? <ol className="mt-3 grid gap-3">
      {result.acoes.map(item => <li key={item.regra_id} className="rounded-xl border border-slate-200 p-3 text-sm text-slate-700">
        <p className="text-xs font-semibold text-maestro-teal">{item.origem === 'ML' ? 'Orientada por perfil' : 'Revisão FinOps por regra'}</p>
        <p className="mt-1 font-semibold">{item.acao}</p>
        <p>{item.justificativa}</p>
        <details className="mt-2">
          <summary className="cursor-pointer font-medium">Evidências e limites</summary>
          <ul className="mt-1 list-inside list-disc">
            {item.evidencias.map(evidence => <li key={evidence.chave}>
              {labels[evidence.chave] ?? evidence.chave}: {formatEvidence(evidence)}
              {evidence.cobertura ? ` (${evidence.cobertura.comDadosObrigatorios} de ${evidence.cobertura.total} registros)` : ''}
            </li>)}
          </ul>
          <p className="mt-1">{item.limitacao}</p>
        </details>
      </li>)}
    </ol> : null}
  </section>;
}

function formatEvidence(evidence: AiRecommendation['evidencias'][number]) {
  if (typeof evidence.valor === 'string') {
    return evidence.valor === 'FIVE_OR_MORE_REQUESTS' ? 'Cinco ou mais requisições' : evidence.valor;
  }
  if (evidence.unidade === 'PROPORCAO') return `${numbers.format(evidence.valor * 100)}%`;
  if (evidence.chave === 'MET-08') return `${numbers.format(evidence.valor)}%`;
  return numbers.format(evidence.valor);
}
