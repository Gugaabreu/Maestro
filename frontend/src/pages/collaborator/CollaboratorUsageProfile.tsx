import { useEffect, useState } from 'react';
import { Trophy } from 'lucide-react';
import { useSearchParams } from 'react-router-dom';
import { AiRecommendationsPanel } from '../../components/analytics/AiRecommendationsPanel';
import { AppShell } from '../../components/layout/AppShell';
import { MaestroMicrolearning } from '../../components/learning/MaestroMicrolearning';
import { getAiUsageProfile, isAxesProfile, type AiUsageInference } from '../../services/aiProfiles';
import { getCollaboratorHourlyTokens } from '../../services/collaboratorHourlyTokens';
import { getCollaboratorMonthlyCalls } from '../../services/collaboratorMonthlyCalls';
import { getCollaboratorToolModelUsage } from '../../services/collaboratorToolModelUsage';
import { getPersonalMetrics } from '../../services/personalMetrics';
import { getMyProfile, type MyProfile } from '../../services/profile';
import { getMyRankingStatus } from '../../services/myRankingStatus';
import { useAuthStore } from '../../store/authStore';
import { useCollaboratorFilters } from '../../store/collaboratorFilters';
import type { AuthenticatedUser } from '../../types/auth';
import { peakTokenHour, summarizeTools } from './CollaboratorProfileCharts';
import { instrumentFor } from './maestro/instruments';
import { ProfileStage, TuningStage } from './maestro/MaestroStage';
import { monthShift } from './usagePeriods';
import './CollaboratorUsageProfile.css';

const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
const date = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', year: 'numeric', timeZone: 'UTC' });
const oldestMonth = '0001-03';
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

function lastDayOf(data: ProfileWindow) {
  const lastDay = new Date(`${data.exclusiveEnd}-01T00:00:00Z`);
  lastDay.setUTCDate(0);
  return lastDay.toISOString().slice(0, 10);
}

function unavailableReason(companyId: string, data: ProfileWindow) {
  if (companyId !== 'C01') return 'A classificação por ML está disponível para a empresa de demonstração.';
  if (data.profileFailed) return 'Não foi possível consultar a classificação. Tente novamente.';
  return (data.inference && profileAvailability[data.inference.profile_status])
    || 'Ainda não há classificação publicada para esta janela.';
}

/** Indicadores da mesma janela que não entram no perfil, mas ajudam a ler o uso. */
function WindowIndicators({ data }: { data: ProfileWindow }) {
  const outsidePolicy = metric(data, 'MET-09', true);
  const successRate = metric(data, 'MET-04');
  const securityEvents = metric(data, 'MET-10');
  const peak = peakTokenHour(data.hours);
  const items = [
    ['Dentro da política', outsidePolicy === null ? null : renderValue(100 - outsidePolicy, '%')],
    ['Sucesso técnico', successRate === null ? null : renderValue(successRate, '%')],
    ['Eventos de segurança', securityEvents === null ? null : `${renderValue(securityEvents)} por 10 mil chamadas`],
    ['Maior consumo de tokens', peak === null ? null : `${String(peak).padStart(2, '0')}h`],
    ...(data.calls ?? []).map((row) => [`Chamadas em ${row.mes}`, renderValue(row.chamadas)] as const),
  ].filter((item): item is [string, string] => item[1] !== null);
  if (!items.length) return null;
  return <section aria-labelledby="window-indicators-heading" className="dossier-disclosure">
    <h2 id="window-indicators-heading" className="text-sm font-semibold">Outros indicadores da janela</h2>
    <dl className="mt-3 grid gap-x-6 gap-y-3 text-sm sm:grid-cols-2 lg:grid-cols-3">
      {items.map(([label, value]) => <div key={label}>
        <dt className="dossier-muted text-xs">{label}</dt>
        <dd className="font-semibold tabular-nums">{value}</dd>
      </div>)}
    </dl>
  </section>;
}

function Dossier({ user, companyId }: { user: AuthenticatedUser; companyId: string }) {
  const [search, setSearch] = useSearchParams();
  const referenceMonth = useCollaboratorFilters(state => state.referenceMonth);
  const setReferenceMonth = useCollaboratorFilters(state => state.setReferenceMonth);
  const [identity, setIdentity] = useState<MyProfile | null>(null);
  const [attempt, setAttempt] = useState(0);
  const [loaded, setLoaded] = useState<{ key: string; data: ProfileWindow | null }>();
  const latestMonth = monthShift(new Date().toISOString().slice(0, 7), -1);
  const requestedMonth = search.get('mes');
  const selectedMonth = validMonth(requestedMonth, latestMonth) ? requestedMonth : referenceMonth;
  // O aviso deve se referir à mesma janela fixa de três meses mostrada no dossiê,
  // independentemente da duração selecionada para o dashboard global.
  const rankingStart = `${monthShift(selectedMonth, -2)}-01T00:00:00`;
  const rankingEnd = `${monthShift(selectedMonth, 1)}-01T00:00:00`;
  const rankingKey = `${companyId}:${rankingStart}:${rankingEnd}`;
  const [ranking, setRanking] = useState<{ key: string; dentroDoTop: boolean } | null>(null);
  const key = `${selectedMonth}:${latestMonth}:${attempt}`;
  const result = loaded?.key === key ? loaded : undefined;
  const data = result?.data;
  const month = selectedMonth;
  const inference = data?.inference;
  const profile = inference?.profile_status === 'ELIGIBLE' && inference.profile_name ? inference : null;

  useEffect(() => {
    if (!validMonth(requestedMonth, latestMonth)) return;
    setReferenceMonth(requestedMonth);
    setSearch(previous => { const next = new URLSearchParams(previous); next.delete('mes'); return next; }, { replace: true });
  }, [requestedMonth, latestMonth, setReferenceMonth, setSearch]);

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

  useEffect(() => {
    const controller = new AbortController();
    setRanking(null);
    void getMyRankingStatus(companyId, rankingStart, rankingEnd, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setRanking({ key: rankingKey, dentroDoTop: result.dentroDoTop }); })
      .catch(() => { if (!controller.signal.aborted) setRanking(null); });
    return () => controller.abort();
  }, [companyId, rankingEnd, rankingKey, rankingStart]);

  const firstName = (identity?.nomePreferencia?.trim() || user.name).split(/\s+/)[0];
  const instrument = instrumentFor(profile?.profile_id);

  return <div className="usage-dossier -m-5 min-h-full px-5 py-7 sm:-m-7 sm:px-7 lg:-m-8 lg:px-8" data-profile={profile?.profile_id ?? 'unavailable'}>
    <div className="mx-auto max-w-[1100px] space-y-5">
      <header className="flex flex-wrap items-end justify-between gap-4">
        <div className="min-w-0">
          <h1 className="font-poppins text-xl font-semibold tracking-tight sm:text-2xl">Meu perfil de uso de IA</h1>
          <p className="dossier-muted mt-1 break-words text-sm">
            {[user.name, identity?.cargo, identity?.departamentoNome].filter(Boolean).join(' · ')}
          </p>
          {data && <p className="dossier-muted mt-0.5 text-sm">{windowLabel(data)}</p>}
        </div>
        <div className="flex max-w-sm flex-col items-start gap-3 sm:items-end">
          {ranking?.key === rankingKey && ranking.dentroDoTop && <div className="maestro-ranking-highlight" role="status">
            <Trophy size={18} aria-hidden="true" />
            <span>Você está entre os destaques do ranking neste período. Parabéns!</span>
          </div>}
          <p className="dossier-muted text-xs">Mês final: {month} · janela fixa de três meses completos. Altere o mês na barra lateral.</p>
        </div>
      </header>

      {!result && <p role="status" className="dossier-muted text-sm">Carregando dados da janela…</p>}
      {result && (!data || data.failed) && <div className="dossier-disclosure flex flex-wrap items-center gap-3">
        <p role="alert" className="text-sm">Não foi possível carregar todos os dados desta janela.</p>
        <button type="button" onClick={() => setAttempt((value) => value + 1)}
          className="min-h-9 rounded-lg border border-white/20 px-3 text-sm font-medium hover:bg-white/10">Tentar novamente</button>
      </div>}
      {data && <>
        {profile
          ? <ProfileStage firstName={firstName} profile={profile} instrument={instrument} hours={data.hours}
            lastDay={lastDayOf(data)} tools={data.tools ? summarizeTools(data.tools) : null} />
          : <TuningStage firstName={firstName} reason={unavailableReason(companyId, data)} />}
        {companyId === 'C01' && !data.profileFailed && <div className="maestro-recommendations">
          <AiRecommendationsPanel key={key} mode="collaborator" companyId={companyId} month={data.month} tone="dark" />
        </div>}
        <section aria-label="Lições curtas para praticar" className="dossier-disclosure flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="min-w-0">
            <h2 className="text-sm font-semibold">Lições curtas para praticar</h2>
            <p className="dossier-muted mt-1 text-sm">Veja se há uma lição disponível para este painel.</p>
          </div>
          <MaestroMicrolearning key={`${companyId}:${user.id}:perfil`} tela="PAINEL_COLABORADOR"
            caminhoCatalogo="/colaborador/aprendizado" />
        </section>
        <WindowIndicators data={data} />
        <details className="dossier-disclosure">
          <summary>Entender esta classificação</summary>
          <p className="dossier-muted mt-3 text-sm leading-6">O perfil descreve padrões de uso, sem medir competência ou produtividade. A janela considera três meses completos.
            {isAxesProfile(profile?.profile_id) && ' Ele compara seu uso com o das pessoas da sua empresa no mesmo período, então pode mudar quando o uso da empresa muda.'}
            {' '}Demonstração com dados sintéticos.</p>
          <p className="dossier-muted mt-2 text-xs">
            {profile ? `Modelo ${profile.model_version}` : 'Sem classificação nesta janela'} · ID {identity?.id ?? user.id}
          </p>
        </details>
      </>}
    </div>
  </div>;
}

export function CollaboratorUsageProfile() {
  const user = useAuthStore((state) => state.user);
  if (!user) return null;

  return <AppShell user={user}>
    <>
      {user.company?.id
        ? <Dossier key={`${user.id}:${user.company.id}`} user={user} companyId={user.company.id} />
        : <p role="status">Empresa indisponível para a sessão atual.</p>}
    </>
  </AppShell>;
}
