import { Activity, Clock3, Fingerprint, Layers3, ShieldCheck, Wrench } from 'lucide-react';
import { useEffect, useState, type ReactNode } from 'react';
import { useSearchParams } from 'react-router-dom';
import { AiRecommendationsPanel } from '../../components/analytics/AiRecommendationsPanel';
import { AppShell } from '../../components/layout/AppShell';
import { getAiUsageProfile, type AiUsageInference } from '../../services/aiProfiles';
import { getCollaboratorHourlyTokens } from '../../services/collaboratorHourlyTokens';
import { getCollaboratorMonthlyCalls } from '../../services/collaboratorMonthlyCalls';
import { getCollaboratorToolModelUsage } from '../../services/collaboratorToolModelUsage';
import { getPersonalMetrics } from '../../services/personalMetrics';
import { getMyProfile, type MyProfile } from '../../services/profile';
import { useAuthStore } from '../../store/authStore';
import type { AuthenticatedUser } from '../../types/auth';
import { peakTokenHour, ProfileClusterChart, ProfileRhythm, summarizeTools, ToolShare } from './CollaboratorProfileCharts';
import { monthShift } from './usagePeriods';

const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
const date = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'UTC' });
const support = 'text-[#b1cbc8]';
const oldestMonth = '0001-03';
const profileTitles: Record<string, string> = {
  P01: 'Uso intensivo e focado',
  P02: 'Uso diversificado, com menos tokens por chamada',
};
const profileAvailability: Partial<Record<AiUsageInference['profile_status'], string>> = {
  INSUFFICIENT_HISTORY: 'Ainda não há três meses completos de histórico para esta janela.',
  NO_OBSERVED_USAGE: 'Não houve uso observado nesta janela.',
  EMPLOYMENT_STATUS_UNDATED: 'O histórico do vínculo não permite atribuir um perfil para esta janela.',
};

function validMonth(value: string | null | undefined, latest: string): value is string {
  return Boolean(value && /^\d{4}-(0[1-9]|1[0-2])$/.test(value) && value >= oldestMonth && value <= latest);
}

function settledValue<T>(result: PromiseSettledResult<T>) {
  return result.status === 'fulfilled' ? result.value : null;
}

async function loadUsageProfile(companyId: string, selectedMonth: string, latestMonth: string, signal: AbortSignal) {
  const request = companyId === 'C01' ? getAiUsageProfile('collaborator', companyId, selectedMonth, signal) : Promise.resolve(null);
  const classification = request.then(
    (snapshot) => ({ snapshot, failed: false }),
    () => ({ snapshot: null, failed: true }),
  );
  const returnedMonth = selectedMonth ? null : (await classification).snapshot?.period.slice(0, 7);
  const month = selectedMonth || (validMonth(returnedMonth, latestMonth) ? returnedMonth : latestMonth);
  const from = monthShift(month, -2);
  const exclusiveEnd = monthShift(month, 1);
  signal.throwIfAborted();
  const [{ snapshot, failed: profileFailed }, sources] = await Promise.all([
    classification,
    Promise.allSettled([
      getPersonalMetrics(companyId, { inicio: from, fim: exclusiveEnd }, signal),
      getCollaboratorToolModelUsage(companyId, from, month, signal),
      getCollaboratorHourlyTokens(companyId, from, month, signal),
      getCollaboratorMonthlyCalls(companyId, from, month, signal),
    ]),
  ]);
  const [metrics, tools, hours, calls] = sources;
  return {
    month,
    from,
    exclusiveEnd,
    inference: snapshot && 'resultado' in snapshot ? snapshot.resultado : null,
    profileFailed,
    metrics: settledValue(metrics)?.metricas ?? [],
    tools: settledValue(tools),
    hours: settledValue(hours),
    calls: settledValue(calls),
    failed: profileFailed || sources.some((source) => source.status === 'rejected'),
  };
}

type ProfileWindow = Awaited<ReturnType<typeof loadUsageProfile>>;

function windowLabel(data: ProfileWindow) {
  const lastDay = new Date(`${data.exclusiveEnd}-01T00:00:00Z`);
  lastDay.setUTCDate(0);
  return `${date.format(new Date(`${data.from}-01T00:00:00Z`))} a ${date.format(lastDay)}`;
}

function metric(data: ProfileWindow, id: string, requireCoverage = false) {
  const entry = data.metrics.find((item) => item.metricId === id);
  if (!entry || entry.status !== 'CONCLUSIVO' || (requireCoverage && !entry.cobertura.completa)) return null;
  return entry.valor;
}

function renderValue(value: number | null, suffix = '') {
  return value === null ? '—' : number.format(value) + suffix;
}

function MetricTile({ label, value, unit, icon, children }: {
  label: string; value: string; unit: string; icon: ReactNode; children?: ReactNode;
}) {
  return <article className="min-w-0 rounded-2xl border border-white/10 bg-[#113e3e] p-5">
    <h3 className="flex items-center gap-2 text-sm font-semibold text-[#d3e8e5]">{icon}{label}</h3>
    <p className="mt-3 font-poppins text-3xl font-semibold tracking-tight tabular-nums">{value}</p>
    <p className={`mt-1 text-sm ${support}`}>{unit}</p>
    {children}
  </article>;
}

function ProfileSummary({ companyId, data, profile }: {
  companyId: string; data: ProfileWindow; profile: AiUsageInference | null;
}) {
  const outsidePolicy = metric(data, 'MET-09', true);
  const peak = peakTokenHour(data.hours);
  const unavailable = companyId !== 'C01' ? 'A classificação por ML está disponível para a empresa de demonstração.'
    : data.profileFailed ? 'Não foi possível consultar a classificação. Tente novamente.'
    : (data.inference && profileAvailability[data.inference.profile_status]) || 'Ainda não há classificação publicada para esta janela.';

  return <section aria-labelledby="profile-summary-heading"
    className="relative isolate overflow-hidden rounded-2xl border border-white/[.15] bg-gradient-to-br from-[#194746] to-[#0b3536] p-5 sm:p-7">
    <div aria-hidden="true" className="absolute -bottom-24 -right-12 -z-10 h-72 w-72 rounded-full bg-[#52ae9140] blur-3xl" />
    <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-4">
      <div className="min-w-0 flex-1 basis-64">
        <p className="flex items-center gap-2 text-xs font-semibold uppercase tracking-widest text-maestro-yellow">
          <Fingerprint size={16} aria-hidden="true" /> Síntese da classificação
        </p>
        <h2 id="profile-summary-heading" className="mt-2 font-poppins text-2xl font-semibold tracking-tight sm:text-3xl">
          {profile ? profileTitles[profile.profile_id ?? ''] ?? profile.profile_name : 'Perfil indisponível'}
        </h2>
        {profile ? <>
          <p className="mt-2 inline-block rounded-lg border border-white/10 bg-white/10 px-3 py-1.5 text-sm font-medium">{profile.profile_name}</p>
          <p className={`mt-3 text-sm ${support}`}>Demonstração com dados sintéticos. A classificação descreve padrões de uso observados.</p>
        </> : <p className={`mt-2 text-sm ${support}`}>{unavailable}</p>}
      </div>
      {profile?.profile_id && <div className="grid h-24 w-24 shrink-0 place-items-center rounded-full border border-[#9af3df]/35 sm:mr-3 sm:h-32 sm:w-32">
        <div className="grid h-20 w-20 place-items-center rounded-full border border-dashed border-[#9af3df]/50 sm:h-28 sm:w-28">
          <span className="rounded-full bg-[#164e46] px-4 py-4 font-poppins text-xl font-semibold tracking-wide text-[#9af3df]" aria-label={`Cluster ${profile.profile_id}`}>
            {profile.profile_id}
          </span>
        </div>
      </div>}
    </div>
    {(outsidePolicy !== null || peak !== null) && <ul className="mt-4 flex flex-wrap gap-x-5 gap-y-2 text-sm text-[#9af3df]">
      {outsidePolicy !== null && <li className="flex items-center gap-2">
        <ShieldCheck size={15} aria-hidden="true" /> Dentro da política · {number.format(100 - outsidePolicy)}%
      </li>}
      {peak !== null && <li className="flex items-center gap-2">
        <Clock3 size={15} aria-hidden="true" /> Maior consumo de tokens · {String(peak).padStart(2, '0')}h
      </li>}
    </ul>}
  </section>;
}

function WindowMetrics({ data, profile }: { data: ProfileWindow; profile: AiUsageInference | null }) {
  const tools = data.tools ? summarizeTools(data.tools) : null;
  const tokensPerCall = profile?.tokens_per_request_3m ?? metric(data, 'MET-03');
  const distinctTools = profile?.distinct_tools_3m ?? tools?.length ?? null;
  const successRate = profile?.success_rate_3m != null ? profile.success_rate_3m * 100 : metric(data, 'MET-04');
  const securityEvents = metric(data, 'MET-10');

  return <section aria-labelledby="profile-metrics-heading">
    <h2 id="profile-metrics-heading" className="mb-3 font-poppins text-lg font-semibold">Métricas da janela</h2>
    <div className="grid gap-3 sm:grid-cols-3">
      <MetricTile label="Intensidade por chamada" value={renderValue(tokensPerCall)} unit="tokens por chamada"
        icon={<Layers3 size={16} className="shrink-0 text-[#9af3df]" aria-hidden="true" />} />
      <MetricTile label="Escopo de ferramentas" value={renderValue(distinctTools)} unit="ferramentas utilizadas"
        icon={<Wrench size={16} className="shrink-0 text-[#9af3df]" aria-hidden="true" />}>
        {tools && <ToolShare tools={tools} />}
      </MetricTile>
      <MetricTile label="Sucesso técnico" value={renderValue(successRate, '%')} unit="das chamadas concluídas com sucesso técnico"
        icon={<Activity size={16} className="shrink-0 text-[#9af3df]" aria-hidden="true" />}>
        <p className={`mt-3 border-t border-white/10 pt-3 text-xs ${support}`}>
          {securityEvents === null ? 'Taxa de eventos de segurança indisponível.'
            : `${number.format(securityEvents)} eventos de segurança registrados por 10 mil chamadas.`}
        </p>
      </MetricTile>
    </div>
  </section>;
}

function Dossier({ user, companyId }: { user: AuthenticatedUser; companyId: string }) {
  const [search, setSearch] = useSearchParams();
  const [identity, setIdentity] = useState<MyProfile | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [loaded, setLoaded] = useState<{ key: string; data: ProfileWindow | null }>();
  const latestMonth = monthShift(new Date().toISOString().slice(0, 7), -1);
  const requestedMonth = search.get('mes');
  const selectedMonth = validMonth(requestedMonth, latestMonth) ? requestedMonth : '';
  const key = `${selectedMonth}:${latestMonth}:${attempt}`;
  const result = loaded?.key === key ? loaded : undefined;
  const data = result?.data;
  const month = selectedMonth || data?.month || '';
  const inference = data?.inference;
  const profile = inference?.profile_status === 'ELIGIBLE' && inference.profile_name ? inference : null;

  useEffect(() => {
    const controller = new AbortController();
    void getMyProfile(controller.signal).then((response) => {
      if (!controller.signal.aborted && response.empresaId === companyId) setIdentity(response);
    }).catch(() => {});
    return () => controller.abort();
  }, [companyId]);

  useEffect(() => {
    const controller = new AbortController();
    void loadUsageProfile(companyId, selectedMonth, latestMonth, controller.signal)
      .then((data) => { if (!controller.signal.aborted) setLoaded({ key, data }); })
      .catch(() => { if (!controller.signal.aborted) setLoaded({ key, data: null }); });
    return () => controller.abort();
  }, [companyId, key, latestMonth, selectedMonth]);

  return <div className="mx-auto max-w-[1400px] space-y-6">
    <header className="flex flex-wrap items-end justify-between gap-4">
      <div className="min-w-0">
        <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight sm:text-4xl">Dossiê de Uso Pessoal</h1>
        <p className={`mt-2 break-words text-sm ${support}`}>
          {[user.name, identity?.cargo, identity?.departamentoNome].filter(Boolean).join(' · ')}
        </p>
        {data && <p className={`mt-1 text-sm ${support}`}>{windowLabel(data)}</p>}
      </div>
      <label className={`flex flex-col gap-1 text-xs ${support}`}>
        Mês final da janela
        <input type="month" value={month} min={oldestMonth} max={latestMonth}
          className="min-h-11 w-full rounded-lg border border-white/20 bg-[#092f30] px-3 text-sm text-white [color-scheme:dark]"
          onChange={(event) => {
            const value = event.target.value;
            if (value && !validMonth(value, latestMonth)) return;
            setSearch((previous) => {
              const next = new URLSearchParams(previous);
              if (value) next.set('mes', value);
              else next.delete('mes');
              return next;
            });
          }} />
      </label>
    </header>

    {!result && <p role="status" className={`border-t border-white/10 pt-5 text-sm ${support}`}>Carregando dados da janela…</p>}
    {result && (!data || data.failed) && <div className="flex flex-wrap items-center gap-3 rounded-xl border border-white/10 bg-[#113e3e] px-4 py-3">
      <p role="alert" className={`text-sm ${support}`}>Não foi possível carregar todos os dados desta janela.</p>
      <button type="button" onClick={() => setAttempt((value) => value + 1)}
        className="min-h-9 rounded-lg border border-white/20 px-3 text-sm font-medium hover:bg-white/10">Tentar novamente</button>
    </div>}
    {data && <>
      <div className="flex flex-wrap items-center gap-2 border-t border-white/10 pt-4 text-xs">
        <span className={`rounded-md px-2 py-1 font-semibold ${profile ? 'bg-[#1e514b] text-[#9af3df]' : 'bg-white/10 text-[#d3e8e5]'}`}>
          {profile ? 'Perfil classificado' : 'Sem classificação'}
        </span>
        {profile && <span className={support}>Modelo {profile.model_version}</span>}
        <span className={support}>ID {identity?.id ?? user.id}</span>
      </div>
      <ProfileSummary companyId={companyId} data={data} profile={profile} />
      <WindowMetrics data={data} profile={profile} />
      <div className={`grid gap-3 ${profile ? 'lg:grid-cols-[1.12fr_1fr]' : ''}`}>
        <ProfileClusterChart profile={profile} />
        <ProfileRhythm from={data.from} to={data.month} hours={data.hours} calls={data.calls} />
      </div>
      {companyId === 'C01' && !data.profileFailed && <AiRecommendationsPanel key={key} mode="collaborator" companyId={companyId} month={data.month} tone="dark" />}
    </>}
  </div>;
}

export function CollaboratorUsageProfile() {
  const user = useAuthStore((state) => state.user);
  if (!user) return null;

  return <AppShell user={user}>
    <div className="-m-5 min-h-full bg-[#082f30] px-5 py-7 text-white sm:-m-7 sm:px-7 lg:-m-8 lg:px-8">
      {user.company?.id
        ? <Dossier key={`${user.id}:${user.company.id}`} user={user} companyId={user.company.id} />
        : <p role="status">Empresa indisponível para a sessão atual.</p>}
    </div>
  </AppShell>;
}
