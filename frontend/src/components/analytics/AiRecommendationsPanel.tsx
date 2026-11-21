import { useEffect, useState } from 'react';
import type { ProfileDashboard } from '../../services/aiProfiles';
import { getAiRecommendations, type AiRecommendation, type AiRecommendations } from '../../services/aiRecommendations';

const numbers = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
const labels: Record<string, string> = {
  usage_evidence_band: 'Volume observado',
  tokens_per_request_3m: 'Tokens por chamada',
  distinct_tools_3m: 'Ferramentas distintas',
  success_rate_3m: 'Sucesso técnico',
  active_days_3m: 'Dias com uso de IA',
  eligible_count: 'Colaboradores elegíveis na amostra',
  profile_share_P01: 'Participação do perfil P01',
  profile_share_P02: 'Participação do perfil P02',
  profile_share_ER: 'Participação do perfil Violoncelo',
  profile_share_EL: 'Participação do perfil Harpa',
  profile_share_BR: 'Participação do perfil Violino',
  profile_share_BL: 'Participação do perfil Flauta',
  'MET-08': 'Faturamento sem modelo identificado',
};

export function AiRecommendationsPanel({ mode, companyId, month, tone = 'light', hideWhenEmpty = false }: {
  mode: ProfileDashboard; companyId: string; month: string; tone?: 'light' | 'dark'; hideWhenEmpty?: boolean;
}) {
  const [result, setResult] = useState<AiRecommendations | null>();
  useEffect(() => {
    const controller = new AbortController();
    getAiRecommendations(mode, companyId, month, controller.signal)
      .then(data => { if (!controller.signal.aborted) setResult(data); })
      .catch(() => { if (!controller.signal.aborted) setResult(null); });
    return () => controller.abort();
  }, [mode, companyId, month]);

  const dark = tone === 'dark';
  const subdued = `mt-2 text-sm ${dark ? 'text-[#b1cbc8]' : 'text-slate-600'}`;

  if (hideWhenEmpty && !result?.acoes.length) return null;

  return <section className={dark ? 'rounded-2xl border border-white/10 bg-[#113e3e] p-5 sm:p-6' : 'mt-5 border-t border-slate-200 pt-4'} aria-label="Próximas ações sugeridas">
    <h3 className={dark ? 'font-poppins text-lg font-semibold' : 'font-semibold text-maestro-navy'}>Próximas ações sugeridas</h3>
    <p className={subdued}>As ações aparecem após a publicação da análise do período selecionado, quando há evidências suficientes.</p>
    {result === undefined ? <p className={subdued}>Carregando sugestões…</p> : null}
    {result === null || result?.estado_ml === 'INDISPONIVEL' ?
      <p className={subdued}>Sugestões personalizadas indisponíveis para esta janela.</p> : null}
    {result?.estado_ml === 'SEM_ACAO_ELEGIVEL' ?
      <p className={subdued}>Nenhuma ação personalizada elegível nesta janela.</p> : null}
    {result?.estado_finops === 'INCONCLUSIVO' ?
      <p className={subdued}>Evidência financeira insuficiente para sugerir uma revisão de custos.</p> : null}
    {result?.acoes.length ? <ol className="mt-3 grid gap-3">
      {result.acoes.map(item => <li key={item.regra_id} className={`rounded-xl border p-3 text-sm ${dark ? 'border-white/10 text-[#d3e8e5]' : 'border-slate-200 text-slate-700'}`}>
        <p className={`text-xs font-semibold ${dark ? 'text-[#9af3df]' : 'text-maestro-teal'}`}>{item.origem === 'ML' ? 'Orientada por perfil' : 'Revisão FinOps por regra'}</p>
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
  if (evidence.unidade === 'DIAS') return `${numbers.format(evidence.valor)} ${evidence.valor === 1 ? 'dia' : 'dias'}`;
  return numbers.format(evidence.valor);
}
