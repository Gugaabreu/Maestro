import { Activity, ArrowDownRight, ArrowRight, ArrowUpRight, CalendarRange, CheckCircle2, Download, Info, Layers3, RefreshCw } from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { dashboardFailure, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { getCollaboratorDashboard, type DashboardFilters, type DashboardPeriod, type DashboardData, type MetricSnapshot } from '../../services/dashboards';
import { downloadDashboardCsv } from '../../services/dashboardCsv';
import { getMyRankingStatus } from '../../services/myRankingStatus';
import { useAuthStore } from '../../store/authStore';

const periods: Array<{ value: DashboardPeriod; label: string }> = [
  { value: 'BIMONTHLY', label: 'Bimestre (2 meses)' },
  { value: 'QUARTERLY', label: 'Trimestre (3 meses)' },
  { value: 'SEMESTERLY', label: 'Semestre (6 meses)' },
];

const details = [
  { id: 'MET-01', name: 'Chamadas de IA', unit: 'chamadas', icon: Activity },
  { id: 'MET-03', name: 'Tokens por chamada', unit: 'tokens/chamada', icon: Layers3 },
  { id: 'MET-04', name: 'Sucesso técnico', unit: '%', icon: CheckCircle2 },
] as const;

function conclusive(value: MetricSnapshot | null | undefined): value is MetricSnapshot & { valor: number } {
  return value?.status === 'CONCLUSIVO' && value.valor !== null;
}

function format(snapshot: MetricSnapshot | null | undefined, unit: string) {
  if (!conclusive(snapshot)) return '—';
  const value = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 }).format(snapshot.valor);
  return unit === '%' ? `${value}%` : unit === 'chamadas' ? value : `${value} ${unit}`;
}

function comparison(data: DashboardData, id: string) {
  const metric = data.metrics.find((item) => item.metricId === id);
  const current = metric?.atual;
  const previous = metric?.anterior;
  if (!current) return { text: 'Dado ausente', direction: 'same' as const };
  if (!conclusive(current)) {
    return { text: current.cobertura.total === 0 ? 'Sem dados no período' : 'Resultado inconclusivo', direction: 'same' as const };
  }
  if (!conclusive(previous)) return { text: 'Sem comparação conclusiva', direction: 'same' as const };
  const delta = current.valor - previous.valor;
  if (delta === 0) return { text: 'Sem mudança em relação ao período anterior', direction: 'same' as const };
  const unit = current.unidade.includes('PERCENTUAL') ? Math.abs(delta) === 1 ? 'ponto percentual' : 'pontos percentuais' : '';
  const amount = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 }).format(Math.abs(delta));
  return { text: `${delta > 0 ? '+' : '−'}${amount}${unit ? ` ${unit}` : ''} em relação ao anterior`, direction: delta > 0 ? 'up' as const : 'down' as const };
}

export function CollaboratorDashboard() {
  const user = useAuthStore((state) => state.user);
  const [period, setPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const [showDefinitions, setShowDefinitions] = useState(false);
  const [insideRanking, setInsideRanking] = useState(false);
  const filters = { period };
  const load = useCallback((requestFilters: DashboardFilters, signal?: AbortSignal) => getCollaboratorDashboard(requestFilters, signal), []);
  const { dashboard, error, loading, retry } = useDashboardQuery(load, filters);
  useEffect(() => {
    if (!user?.company?.id || !dashboard || loading || error) { setInsideRanking(false); return; }
    const controller = new AbortController();
    setInsideRanking(false);
    void getMyRankingStatus(user.company.id, dashboard.currentPeriod.from, dashboard.currentPeriod.to, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setInsideRanking(result.dentroDoTop); })
      .catch(() => { if (!controller.signal.aborted) setInsideRanking(false); });
    return () => controller.abort();
  }, [user?.company?.id, dashboard, loading, error]);
  const firstName = useMemo(() => user?.name.trim().split(/\s+/)[0] ?? '', [user?.name]);
  const failure = error ? dashboardFailure(error, true) : null;
  if (!user) return null;

  return <AppShell user={user}><main className="mx-auto max-w-[1400px] pb-10">
    <header className="flex flex-col justify-between gap-5 lg:flex-row lg:items-center">
      <div><p className="text-sm font-semibold text-maestro-teal">Seu espaço pessoal</p><h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy sm:text-4xl">Olá, {firstName}</h1></div>
      <div className="flex flex-1 items-center justify-end gap-3">{insideRanking && <p role="status" className="max-w-60 rounded-xl bg-white px-4 py-3 text-sm font-medium text-maestro-navy shadow-sm">Você está entre as pessoas do ranking neste período. Parabéns!</p>}<div className="relative flex h-24 w-28 shrink-0 items-center justify-center overflow-hidden" aria-hidden="true"><div className="absolute h-20 w-20 rounded-full bg-[#dce9bd] sm:h-24 sm:w-24"/><img src={insideRanking ? '/mascote-batuta-trophy.png' : '/mascote-batuta-joy.png'} alt="" className="relative z-10 h-28 w-28 -scale-x-100 object-contain sm:h-32 sm:w-32"/></div></div>
    </header>
    <section aria-label="Filtros" className="mt-5 flex flex-wrap items-center justify-between gap-3">
      <div className="flex items-center gap-2 text-xs text-slate-500"><CalendarRange size={16} className="text-maestro-teal" aria-hidden="true"/><span>{dashboard?.currentPeriod.label ?? 'Período selecionado'} · comparação automática com o período anterior</span></div>
      <div className="flex flex-wrap gap-2"><label className="sr-only" htmlFor="collaborator-period">Período</label><select id="collaborator-period" aria-label="Período" value={period} onChange={(event) => setPeriod(event.target.value as DashboardPeriod)} className="min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy">{periods.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}</select></div>
    </section>
    {loading ? <div role="status" className="mt-5 rounded-2xl bg-white p-8 text-center text-sm text-slate-500"><RefreshCw className="mx-auto animate-spin text-maestro-teal" size={22} aria-hidden="true"/><p className="mt-3">Carregando indicadores…</p></div> : failure ? <div role="alert" className="mt-5 rounded-2xl bg-white p-5 text-sm text-rose-700"><strong>{failure.title}</strong><p className="mt-1 text-slate-600">{failure.message}</p>{failure.retry && <button onClick={() => void retry()} className="mt-3 rounded-lg bg-maestro-navy px-4 py-2 text-white">Tentar novamente</button>}</div> : dashboard && <>
      <section aria-label="Indicadores pessoais" className="mt-5 grid gap-px overflow-hidden rounded-2xl bg-[#32605a] sm:grid-cols-3">
        {details.map((item) => { const metric = dashboard.metrics.find((entry) => entry.metricId === item.id); const state = comparison(dashboard, item.id); const Icon = item.icon; const StateIcon = state.direction === 'up' ? ArrowUpRight : state.direction === 'down' ? ArrowDownRight : ArrowRight; return <article key={item.id} className="bg-[#003b37] p-5 text-white sm:p-6"><div className="flex items-center gap-2 text-sm text-white/75"><Icon size={16} className="text-maestro-yellow" aria-hidden="true"/>{item.name}</div><p className="mt-3 font-poppins text-3xl font-semibold tracking-tight">{format(metric?.atual, item.unit)}</p><p className="mt-2 flex items-center gap-1.5 text-xs text-[#d6e2b9]"><StateIcon size={14} aria-hidden="true"/>{state.text}</p></article>; })}
      </section>
      <div className="mt-4 flex flex-wrap items-center justify-between gap-3"><button type="button" aria-expanded={showDefinitions} onClick={() => setShowDefinitions(!showDefinitions)} className="inline-flex min-h-10 items-center gap-2 text-sm font-semibold text-maestro-teal"><Info size={16} aria-hidden="true"/>Entender os indicadores</button><button type="button" onClick={() => downloadDashboardCsv({ ...dashboard, metrics: dashboard.metrics.filter((metric) => ['MET-01', 'MET-03', 'MET-04'].includes(metric.metricId)) }, { view: 'Dashboard individual do colaborador', scope: 'Somente o colaborador autenticado', companyId: user.company?.id, companyName: user.company?.name })} className="inline-flex min-h-10 items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 text-sm font-semibold text-maestro-navy"><Download size={16} aria-hidden="true"/>Baixar meus indicadores</button></div>
      {showDefinitions && <div className="mt-2 rounded-xl bg-white p-4 text-sm leading-6 text-slate-600">Chamadas: quantidade de solicitações registradas. Tokens por chamada: média de tokens utilizados. Sucesso técnico: proporção de chamadas concluídas sem falha técnica; não indica se a resposta foi útil. A variação descreve seu uso e não representa uma avaliação de produtividade.</div>}
    </>}
    <section aria-labelledby="profile-invitation-title" className="mt-7 overflow-hidden rounded-2xl bg-[#dce9bd] text-maestro-navy">
      <div className="grid items-center gap-3 px-6 py-5 sm:grid-cols-[140px_minmax(0,1fr)] sm:gap-6 sm:px-8 lg:grid-cols-[160px_minmax(0,1fr)_auto] lg:gap-8 lg:py-4">
        <img src="/Maestro_colaborador.png" alt="" className="mx-auto h-36 w-36 object-contain sm:h-40 sm:w-40" aria-hidden="true" />
        <div className="min-w-0 text-center sm:text-left">
          <p className="text-xs font-semibold uppercase tracking-widest text-maestro-teal">Um convite do Maestro</p>
          <h2 id="profile-invitation-title" className="mt-2 font-poppins text-2xl font-semibold leading-tight sm:text-3xl">Quer ver como você tem usado IA?</h2>
          <p className="mt-2 text-sm leading-6 text-[#32605a]">Eu te mostro o seu perfil de uso e o que ele revela sobre este período.</p>
        </div>
        <a href="/colaborador/perfil-de-uso" className="mx-auto inline-flex min-h-11 w-fit items-center justify-center gap-2 rounded-xl bg-[#003b37] px-5 py-3 text-sm font-semibold text-white transition-colors hover:bg-maestro-teal focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-maestro-navy sm:col-start-2 sm:mx-0 lg:col-auto">Ver meu perfil de uso <ArrowRight size={17} aria-hidden="true" /></a>
      </div>
    </section>
  </main></AppShell>;
}
