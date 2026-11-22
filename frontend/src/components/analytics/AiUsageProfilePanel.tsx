import { useEffect, useState } from 'react';
import { AiRecommendationsPanel } from './AiRecommendationsPanel';
import {
  getAiUsageProfile, isAxesProfile, profileTitle, type AiUsageInference, type AiUsageProfileSnapshot, type MajorityProfile,
  type ProfileDashboard,
} from '../../services/aiProfiles';
import { getAdminDashboard, getPlatformAdminDashboard, type DashboardData } from '../../services/dashboards';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { useManagerFilters } from '../../store/managerFilters';

const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
const currency = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD' });
const unavailable = 'Perfil de uso indisponível para esta janela.';
const unavailableByStatus: Partial<Record<AiUsageInference['profile_status'], string>> = {
  INSUFFICIENT_HISTORY: 'Ainda não há três meses completos de histórico para esta janela.',
  NO_OBSERVED_USAGE: 'Não houve uso observado nesta janela.',
  EMPLOYMENT_STATUS_UNDATED: 'O histórico do vínculo não permite atribuir um perfil para esta janela.',
};

export function AiUsageProfilePanel({ mode, companyId, darkCard = false }: { mode: ProfileDashboard; companyId: string; darkCard?: boolean }) {
  if (companyId !== 'C01') return null;
  return <ProfilePanel key={`${mode}:${companyId}`} mode={mode} companyId={companyId} darkCard={darkCard} />;
}

function ProfilePanel({ mode, companyId, darkCard }: { mode: ProfileDashboard; companyId: string; darkCard: boolean }) {
  const [localMonth, setLocalMonth] = useState('');
  const referenceMonth = useAnalysisFilters(state => state.referenceMonth);
  const managerMonth = useManagerFilters(state => state.referenceMonth);
  const month = mode === 'company-admin' ? referenceMonth : mode === 'manager' ? managerMonth : localMonth;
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
  const dark = mode === 'manager' || darkCard;
  const title = mode === 'collaborator' ? 'Meu perfil de uso de IA'
    : dark ? 'Perfis de uso de IA' : 'Perfis de uso na empresa';

  return (
    <section aria-label={title} className={dark
      ? 'flex h-full min-w-0 flex-col rounded-2xl bg-[#082f30] p-5 text-white shadow-sm sm:p-6'
      : 'mx-auto mt-6 max-w-[1400px] rounded-2xl bg-white p-5 shadow-sm'}>
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          {dark && <p className="mb-1 text-[11px] font-semibold uppercase tracking-[0.16em] text-maestro-yellow">{mode === 'manager' ? 'Leitura de uso do departamento' : 'Leitura de uso da empresa'}</p>}
          <h2 className={`font-poppins font-semibold ${dark ? 'text-xl text-white' : 'text-lg text-maestro-navy'}`}>{title}</h2>
          {!dark && <p className="mt-1 text-sm text-slate-500">Cada janela termina no mês selecionado e cobre três meses completos.</p>}
        </div>
        {mode !== 'company-admin' && mode !== 'manager' && <label className="text-xs text-slate-600">
          Mês final do perfil
          <input type="month" value={month || snapshot?.period.slice(0, 7) || ''}
            onChange={event => setLocalMonth(event.target.value)} className="ml-2 rounded-lg border border-slate-200 p-2" />
        </label>}
      </div>
      {!selected ? <p className={`mt-4 text-sm ${dark ? 'text-[#b1cbc8]' : 'text-slate-500'}`}>Carregando perfil de uso…</p>
        : snapshot ? <SnapshotContent snapshot={snapshot} mode={mode} dark={dark} />
        : <p className={`mt-4 text-sm ${dark ? 'text-[#b1cbc8]' : 'text-slate-600'}`}>{unavailable}</p>}
      {dark ? <div className="mt-auto pt-5"><AiRecommendationsPanel key={month} mode={mode} companyId={companyId} month={month} tone="dark" hideWhenEmpty /></div>
        : <AiRecommendationsPanel key={month} mode={mode} companyId={companyId} month={month} />}
    </section>
  );
}

function SnapshotContent({ snapshot, mode, dark }: { snapshot: AiUsageProfileSnapshot; mode: ProfileDashboard; dark: boolean }) {
  if ('resultado' in snapshot) {
    const result = snapshot.resultado;
    if (!result?.profile_name) {
      return <p className={`mt-3 text-sm ${mode === 'manager' ? 'text-[#b1cbc8]' : 'text-slate-600'}`}>{(result && unavailableByStatus[result.profile_status]) || unavailable}</p>;
    }
    return <div className={`mt-3 text-sm ${mode === 'manager' ? 'text-[#d3e8e5]' : 'text-slate-700'}`}>
      <p className={`mb-1 text-xs ${mode === 'manager' ? 'text-[#b1cbc8]' : 'text-slate-500'}`}>Demonstração com dados sintéticos.</p>
      <p className={`font-semibold ${mode === 'manager' ? 'text-white' : 'text-maestro-navy'}`}>
        {isAxesProfile(result.profile_id) ? `${profileTitle(result.profile_id)} · ${result.profile_name}` : result.profile_name}
      </p>
      <ProfileModelNote version={result.model_version} dark={mode === 'manager'} />
      <p className="mt-1">{isAxesProfile(result.profile_id)
        ? <>Na sua janela: {format(result.tokens_per_request_3m)} tokens por chamada e {format(result.active_days_3m ?? null)} dias com uso de IA.</>
        : <>Na sua janela: {format(result.tokens_per_request_3m)} tokens por chamada,
          {' '}{format(result.distinct_tools_3m)} ferramentas e {formatRatio(result.success_rate_3m)} de sucesso técnico.</>}</p>
    </div>;
  }
  if (mode === 'manager') return <MajorityContent majority={snapshot.majority ?? null} />;
  return <>
    <Distribution groups={snapshot.distribution} version={snapshot.model_version} dark={dark} />
    {!dark && (mode === 'company-admin' || mode === 'platform-admin') &&
      <CompanyIndicators key={snapshot.period} mode={mode} companyId={snapshot.company_id} period={snapshot.period} />}
  </>;
}

function MajorityContent({ majority }: { majority: MajorityProfile | null }) {
  if (!majority) return <p className="mt-4 text-sm text-[#b1cbc8]">Perfil predominante indisponível nesta janela.</p>;
  if (majority.status === 'SEM_PERFIS_ELEGIVEIS') {
    return <p className="mt-4 text-sm text-[#b1cbc8]">Ainda não há pessoas com perfil calculado nesta janela.</p>;
  }
  if (majority.status === 'EMPATE') {
    return <p className="mt-4 text-sm text-[#b1cbc8]">Dois ou mais perfis empatam na maior participação nesta janela; não há um predominante.</p>;
  }
  if (!majority.profile_id || majority.profile_share === null) {
    return <p className="mt-4 text-sm text-[#b1cbc8]">Perfil predominante indisponível nesta janela.</p>;
  }
  return <><div className="mt-5 min-w-0 rounded-xl border border-white/10 bg-[#164545] p-4 sm:p-5">
    <span className="inline-block rounded bg-[#a9eadb] px-2 py-1 text-[11px] font-semibold uppercase tracking-wide text-[#003c35]">Perfil predominante · {majority.profile_id}</span>
    <h3 className="mt-3 font-poppins text-lg font-semibold text-white">{profileTitle(majority.profile_id, majority.profile_name)}</h3>
    {isAxesProfile(majority.profile_id) && majority.profile_name && <p className="mt-1 text-sm text-[#d3e8e5]">{majority.profile_name}</p>}
    <p className="mt-3 font-poppins text-3xl font-semibold tabular-nums text-white">{formatRatio(majority.profile_share)}</p>
    <p className="text-xs text-[#b1cbc8]">{majority.profile_count !== null && majority.eligible_count !== null
      ? `${format(majority.profile_count)} de ${format(majority.eligible_count)} pessoas com perfil calculado neste departamento`
      : 'das pessoas com perfil calculado neste departamento'}</p>
  </div>
  <div className="mt-4 space-y-2 text-sm">
    <details className="rounded-lg border border-white/10 px-4 py-3"><summary className="cursor-pointer font-semibold text-white">Entender a seção</summary>
      <p className="mt-2 text-[#b1cbc8]">Os perfis mostram padrões de uso no departamento, sem medir competência ou produtividade. A análise considera três meses completos até o mês selecionado.</p>
    </details>
    {majority.action && <details className="rounded-lg border border-white/10 px-4 py-3"><summary className="cursor-pointer font-semibold text-white">Ver recomendação</summary>
      <p className="mt-2 font-semibold text-white">{majority.action}</p>
      {majority.rationale && <p className="mt-1 leading-5 text-[#b1cbc8]">{majority.rationale}</p>}
    </details>}
  </div></>;
}

type DistributionSnapshot = Extract<AiUsageProfileSnapshot, { distribution: unknown }>;

function Distribution({ groups, version, dark = false }: { groups: DistributionSnapshot['distribution']; version: string | null; dark?: boolean }) {
  const subdued = dark ? 'text-[#b1cbc8]' : 'text-slate-600';
  if (!groups?.length) return <p className={`mt-3 text-sm ${subdued}`}>{unavailable}</p>;
  if (groups[0].sample_decision === 'INSUFFICIENT_COMPANY_SAMPLE_SUPPRESS_DISTRIBUTION') {
    return <p className={`mt-3 text-sm ${subdued}`}>Amostra insuficiente para mostrar a distribuição de perfis.</p>;
  }
  return <>
    <p className={`mt-3 text-xs ${dark ? 'text-[#b1cbc8]' : 'text-slate-500'}`}>Demonstração com dados sintéticos.</p>
    {!dark && <ProfileModelNote version={version} />}
    <ul className={`mt-3 grid gap-2 ${dark ? (groups.length > 2 ? 'sm:grid-cols-2' : '') : 'text-sm text-slate-700'}`}>
      {groups.map(group => dark ? <li key={group.profile_id} className="min-w-0 rounded-xl border border-white/10 bg-[#164545] p-4">
        <span className="inline-block rounded bg-[#a9eadb] px-2 py-1 text-[11px] font-semibold uppercase tracking-wide text-[#003c35]">Perfil {(isAxesProfile(group.profile_id) ? profileTitle(group.profile_id) : group.profile_id) ?? 'não identificado'}</span>
        <p className="mt-2 text-sm font-semibold text-white">{group.profile_name ?? 'Perfil sem identificação'}</p>
        <p className="mt-2 font-poppins text-2xl font-semibold tabular-nums text-white">{formatRatio(group.profile_share)} <span className="font-inter text-xs font-normal text-[#b1cbc8]">· {format(group.profile_count)} pessoas</span></p>
      </li> : <li key={group.profile_id}>
        <strong>{formatRatio(group.profile_share)}</strong> · {isAxesProfile(group.profile_id) ? `${profileTitle(group.profile_id)}: ` : ''}{group.profile_name} ({format(group.profile_count)} colaboradores)
      </li>)}
    </ul>
    {dark && <p className="mt-3 text-xs text-[#b1cbc8]">{version && `Modelo ${version}. `}Participação entre pessoas elegíveis na janela.</p>}
  </>;
}

function ProfileModelNote({ version, dark = false }: { version: string | null; dark?: boolean }) {
  return <p className={`mt-1 text-xs ${dark ? 'text-[#b1cbc8]' : 'text-slate-600'}`}>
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
