import { useEffect, useState } from 'react';
import { AiRecommendationsPanel } from './AiRecommendationsPanel';
import { getAiUsageProfile, type AiUsageInference, type AiUsageProfileSnapshot, type ProfileDashboard } from '../../services/aiProfiles';
import { getAdminDashboard, getPlatformAdminDashboard, type DashboardData } from '../../services/dashboards';
import { useAnalysisFilters } from '../../store/analysisFilters';

const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
const currency = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD' });
const unavailable = 'Perfil de uso indisponível para esta janela.';
const unavailableByStatus: Partial<Record<AiUsageInference['profile_status'], string>> = {
  INSUFFICIENT_HISTORY: 'Ainda não há três meses completos de histórico para esta janela.',
  NO_OBSERVED_USAGE: 'Não houve uso observado nesta janela.',
  EMPLOYMENT_STATUS_UNDATED: 'O histórico do vínculo não permite atribuir um perfil para esta janela.',
};

export function AiUsageProfilePanel({ mode, companyId }: { mode: ProfileDashboard; companyId: string }) {
  if (companyId !== 'C01') return null;
  return <ProfilePanel key={`${mode}:${companyId}`} mode={mode} companyId={companyId} />;
}

function ProfilePanel({ mode, companyId }: { mode: ProfileDashboard; companyId: string }) {
  const [localMonth, setLocalMonth] = useState('');
  const referenceMonth = useAnalysisFilters(state => state.referenceMonth);
  const month = mode === 'company-admin' ? referenceMonth : localMonth;
  const [state, setState] = useState<{ month: string; snapshot: AiUsageProfileSnapshot | null } | null>(null);

  useEffect(() => {
    const request = new AbortController();
    getAiUsageProfile(mode, companyId, month, request.signal)
      .then(snapshot => { if (!request.signal.aborted) setState({ month, snapshot }); })
      .catch(() => { if (!request.signal.aborted) setState({ month, snapshot: null }); });
    return () => request.abort();
  }, [mode, companyId, month]);

  const selected = state?.month === month ? state : null;
  const snapshot = selected?.snapshot;
  const title = mode === 'collaborator' ? 'Meu perfil de uso de IA'
    : mode === 'manager' ? 'Perfis de uso no departamento' : 'Perfis de uso na empresa';

  return (
    <section aria-label={title} className="mx-auto mt-6 max-w-[1400px] rounded-2xl bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h2 className="font-poppins text-lg font-semibold text-maestro-navy">{title}</h2>
          <p className="mt-1 text-sm text-slate-500">Cada janela termina no mês selecionado e cobre três meses completos.</p>
        </div>
        {mode !== 'company-admin' && <label className="text-xs text-slate-600">
          Mês final do perfil
          <input type="month" value={month || snapshot?.period.slice(0, 7) || ''}
            onChange={event => setLocalMonth(event.target.value)} className="ml-2 rounded-lg border border-slate-200 p-2" />
        </label>}
      </div>
      {!selected ? <p className="mt-3 text-sm text-slate-500">Carregando perfil de uso…</p>
        : snapshot ? <SnapshotContent snapshot={snapshot} mode={mode} />
        : <p className="mt-3 text-sm text-slate-600">{unavailable}</p>}
      <AiRecommendationsPanel key={month} mode={mode} companyId={companyId} month={month} />
    </section>
  );
}

function SnapshotContent({ snapshot, mode }: { snapshot: AiUsageProfileSnapshot; mode: ProfileDashboard }) {
  if ('resultado' in snapshot) {
    const result = snapshot.resultado;
    if (!result?.profile_name) {
      return <p className="mt-3 text-sm text-slate-600">{(result && unavailableByStatus[result.profile_status]) || unavailable}</p>;
    }
    return <div className="mt-3 text-sm text-slate-700">
      <p className="mb-1 text-xs text-slate-500">Demonstração com dados sintéticos.</p>
      <p className="font-semibold text-maestro-navy">{result.profile_name}</p>
      <ProfileModelNote version={result.model_version} />
      <p className="mt-1">Na sua janela: {format(result.tokens_per_request_3m)} tokens por chamada,
        {' '}{format(result.distinct_tools_3m)} ferramentas e {formatRatio(result.success_rate_3m)} de sucesso técnico.</p>
    </div>;
  }
  return <>
    <Distribution groups={snapshot.distribution} version={snapshot.model_version} />
    {(mode === 'company-admin' || mode === 'platform-admin') &&
      <CompanyIndicators key={snapshot.period} mode={mode} companyId={snapshot.company_id} period={snapshot.period} />}
  </>;
}

type DistributionSnapshot = Extract<AiUsageProfileSnapshot, { distribution: unknown }>;

function Distribution({ groups, version }: { groups: DistributionSnapshot['distribution']; version: string | null }) {
  if (!groups?.length) return <p className="mt-3 text-sm text-slate-600">{unavailable}</p>;
  if (groups[0].sample_decision === 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION') {
    return <p className="mt-3 text-sm text-slate-600">Amostra insuficiente para mostrar a distribuição de perfis.</p>;
  }
  return <>
    <p className="mt-3 text-xs text-slate-500">Demonstração com dados sintéticos.</p>
    <ProfileModelNote version={version} />
    <ul className="mt-3 grid gap-2 text-sm text-slate-700">
      {groups.map(group => <li key={group.profile_id}>
        <strong>{formatRatio(group.profile_share)}</strong> · {group.profile_name} ({format(group.profile_count)} colaboradores)
      </li>)}
    </ul>
  </>;
}

function ProfileModelNote({ version }: { version: string | null }) {
  return <p className="mt-1 text-xs text-slate-600">
    {version && <span>Modelo {version}. </span>}O perfil descreve padrões de uso observados. Competência e produtividade exigem avaliação própria.
  </p>;
}

const indicators = [
  ['MET-02', 'Adoção', '%'], ['MET-05', 'Custo', 'USD'],
  ['MET-09', 'Chamadas fora das regras de uso', '%'], ['MET-10', 'Alertas de segurança por 10 mil chamadas', ''],
] as const;

function CompanyIndicators({ mode, companyId, period }: {
  mode: 'company-admin' | 'platform-admin'; companyId: string; period: string;
}) {
  const [dashboard, setDashboard] = useState<DashboardData | null>(null);
  useEffect(() => {
    const request = new AbortController();
    const filters = { period: 'QUARTERLY' as const, referenceMonth: period.slice(0, 7) };
    const result = mode === 'platform-admin'
      ? getPlatformAdminDashboard({ ...filters, companyId }, request.signal)
      : getAdminDashboard(filters, request.signal);
    result.then(data => { if (!request.signal.aborted) setDashboard(data); }).catch(() => {});
    return () => request.abort();
  }, [mode, companyId, period]);

  return <dl className="mt-4 grid gap-3 text-sm text-slate-700 sm:grid-cols-4" aria-label="Indicadores da mesma janela">
    {indicators.map(([id, label, unit]) => {
      const value = dashboard?.metrics.find(metric => metric.metricId === id)?.atual?.valor ?? null;
      const text = value === null ? 'Indisponível' : unit === 'USD' ? currency.format(value) : number.format(value) + unit;
      return <div key={id}><dt>{label}</dt><dd className="font-semibold">{text}</dd></div>;
    })}
  </dl>;
}

function format(value: number | null) {
  return value === null ? 'Indisponível' : number.format(value);
}

function formatRatio(value: number | null) {
  return value === null ? 'Indisponível' : `${number.format(value * 100)}%`;
}
