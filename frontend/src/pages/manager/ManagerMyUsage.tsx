import { useEffect, useMemo, useState } from 'react';
import { ArrowDownRight, ArrowRight, ArrowUpRight, CalendarRange, Activity, Layers3, CheckCircle2 } from 'lucide-react';
import { AppShell } from '../../components/layout/AppShell';
import { PersonalTaskTimePanel } from '../../components/analytics/PersonalTaskTimePanel';
import { getCollaboratorHourlyTokens, type HourlyTokens } from '../../services/collaboratorHourlyTokens';
import { getCollaboratorMonthlyCalls } from '../../services/collaboratorMonthlyCalls';
import { getCollaboratorToolModelUsage } from '../../services/collaboratorToolModelUsage';
import type { DashboardData, DashboardPeriod } from '../../services/dashboards';
import { getManagerPersonalDashboard } from '../../services/managerPersonalDashboard';
import { useAuthStore } from '../../store/authStore';
import { ManagerMonthlyCalls, ManagerTokensTrend, ManagerToolTreemap, ManagerUsageCalendar, type ManagerUsageDay } from './ManagerUsageCharts';

const options: Array<{ period: DashboardPeriod; months: number; label: string }> = [
  { period: 'BIMONTHLY', months: 2, label: 'Bimestre (2 meses)' },
  { period: 'QUARTERLY', months: 3, label: 'Trimestre (3 meses)' },
  { period: 'SEMESTERLY', months: 6, label: 'Semestre (6 meses)' },
];
const shift = (month: string, amount: number) => {
  const [year, part] = month.split('-').map(Number);
  return new Date(Date.UTC(year, part - 1 + amount, 1)).toISOString().slice(0, 7);
};
const exact = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const integer = new Intl.NumberFormat('pt-BR');

function metric(data: DashboardData, id: string, previous = false) {
  const entry = data.metrics.find((item) => item.metricId === id);
  const value = previous ? entry?.anterior : entry?.atual;
  return value?.status === 'CONCLUSIVO' ? value.valor : null;
}

function makeDays(from: string, to: string, hours: HourlyTokens[]): ManagerUsageDay[] {
  const byDate = new Map<string, HourlyTokens[]>();
  hours.forEach((item) => byDate.set(item.dia, [...(byDate.get(item.dia) ?? []), item]));
  const days: ManagerUsageDay[] = [];
  for (let date = new Date(`${from}-01T12:00:00Z`); date < new Date(`${shift(to, 1)}-01T12:00:00Z`); date.setUTCDate(date.getUTCDate() + 1)) {
    const key = date.toISOString().slice(0, 10);
    const entries = byDate.get(key) ?? [];
    days.push({ date: key, hours: entries, total: entries.some((entry) => entry.tokens === null)
      ? null : entries.reduce((sum, entry) => sum + (entry.tokens ?? 0), 0) });
  }
  return days;
}

function display(value: number | null, id: string) {
  if (value === null) return 'Inconclusivo';
  if (id === 'MET-04') return `${exact.format(value)}%`;
  if (id === 'MET-03') return `${exact.format(value)} tokens/chamada`;
  return integer.format(value);
}

function deltaText(current: number | null, previous: number | null, id: string) {
  if (current === null || previous === null) return { text: 'Sem comparação conclusiva', direction: 'same' as const };
  const delta = current - previous;
  if (Math.abs(delta) < 0.05) return { text: 'Sem mudança em relação ao período anterior', direction: 'same' as const };
  const amount = id === 'MET-01' ? integer.format(Math.abs(delta)) : exact.format(Math.abs(delta));
  return { text: `${delta > 0 ? '+' : '−'}${amount}${id === 'MET-04' ? Math.abs(delta) === 1 ? ' ponto percentual' : ' pontos percentuais' : ''} em relação ao período anterior`, direction: delta > 0 ? 'up' as const : 'down' as const };
}

export function ManagerMyUsage() {
  const user = useAuthStore((state) => state.user);
  const previousMonth = new Date(); previousMonth.setDate(1); previousMonth.setMonth(previousMonth.getMonth() - 1);
  const lastCompleteMonth = `${previousMonth.getFullYear()}-${String(previousMonth.getMonth() + 1).padStart(2, '0')}`;
  const [referenceMonth, setReferenceMonth] = useState(lastCompleteMonth);
  const [period, setPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const [dashboard, setDashboard] = useState<DashboardData | null>(null);
  const [hours, setHours] = useState<HourlyTokens[]>([]);
  const [models, setModels] = useState<Array<{ ferramentaId: string; ferramentaNome: string; modeloId: string; modeloNome: string; chamadas: number }>>([]);
  const [calls, setCalls] = useState<Array<{ mes: string; chamadas: number }>>([]);
  const [loading, setLoading] = useState(true);
  const [failed, setFailed] = useState(false);
  const [chartFailures, setChartFailures] = useState<string[]>([]);
  const companyId = user?.company?.id;
  const monthCount = options.find((item) => item.period === period)?.months ?? 2;
  const currentRange = { inicio: shift(referenceMonth, 1 - monthCount), fim: shift(referenceMonth, 1) };
  const previousRange = { inicio: shift(currentRange.inicio, -monthCount), fim: currentRange.inicio };
  const chartEnd = shift(currentRange.fim, -1);

  useEffect(() => {
    if (!companyId) return;
    const controller = new AbortController();
    setLoading(true); setFailed(false); setChartFailures([]); setDashboard(null); setHours([]); setModels([]); setCalls([]);
    const overview = getManagerPersonalDashboard(companyId, period, currentRange, previousRange, controller.signal);
    const detailRequests = Promise.allSettled([
      getCollaboratorHourlyTokens(companyId, currentRange.inicio, chartEnd, controller.signal),
      getCollaboratorToolModelUsage(companyId, currentRange.inicio, chartEnd, controller.signal),
      getCollaboratorMonthlyCalls(companyId, currentRange.inicio, chartEnd, controller.signal),
    ]);
    void Promise.allSettled([overview, detailRequests]).then(([overviewResult, detailsResult]) => {
      if (controller.signal.aborted) return;
      if (overviewResult.status === 'fulfilled') setDashboard(overviewResult.value); else setFailed(true);
      if (detailsResult.status === 'fulfilled') {
        const [hourly, tools, monthly] = detailsResult.value;
        if (hourly.status === 'fulfilled') setHours(hourly.value); else setChartFailures((items) => [...items, 'calendário']);
        if (tools.status === 'fulfilled') setModels(tools.value); else setChartFailures((items) => [...items, 'ferramentas']);
        if (monthly.status === 'fulfilled') setCalls(monthly.value); else setChartFailures((items) => [...items, 'chamadas']);
      }
    }).finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [companyId, period, currentRange.inicio, currentRange.fim, previousRange.inicio, previousRange.fim, chartEnd]);

  const days = useMemo(() => makeDays(currentRange.inicio, chartEnd, hours), [currentRange.inicio, chartEnd, hours]);
  const monthlyCalls = useMemo(() => {
    const byMonth = new Map(calls.map((item) => [item.mes, item.chamadas]));
    const result: Array<{ mes: string; chamadas: number }> = [];
    for (let month = currentRange.inicio; month <= chartEnd; month = shift(month, 1)) result.push({ mes: month, chamadas: byMonth.get(month) ?? 0 });
    return result;
  }, [calls, currentRange.inicio, chartEnd]);

  if (!user) return null;
  const metrics = [
    { id: 'MET-01', title: 'Chamadas de IA', icon: Activity },
    { id: 'MET-03', title: 'Tokens por chamada', icon: Layers3 },
    { id: 'MET-04', title: 'Sucesso técnico', icon: CheckCircle2 },
  ];
  return <AppShell user={user}><main className="mx-auto max-w-[1400px] pb-12">
    <header><p className="text-sm font-semibold text-maestro-teal">Seu espaço pessoal</p><h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy sm:text-4xl">Meu uso</h1><p className="mt-2 text-sm text-slate-600">Seus indicadores e os detalhes do seu uso de IA.</p></header>
    <section aria-label="Filtros" className="mt-5 flex flex-wrap items-center justify-between gap-3"><div className="flex items-center gap-2 text-xs text-slate-500"><CalendarRange size={16} className="text-maestro-teal" aria-hidden="true"/><span>{dashboard?.currentPeriod.label ?? 'Período selecionado'} · comparação automática com o período anterior</span></div><div className="flex flex-wrap gap-3"><label className="text-xs text-slate-500">Mês de referência<input type="month" aria-label="Mês de referência do meu uso" max={lastCompleteMonth} value={referenceMonth} onChange={(event) => event.target.value && setReferenceMonth(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"/></label><label className="text-xs text-slate-500">Período<select aria-label="Período do meu uso" value={period} onChange={(event) => setPeriod(event.target.value as DashboardPeriod)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy">{options.map((option) => <option key={option.period} value={option.period}>{option.label}</option>)}</select></label></div></section>
    {loading ? <p role="status" className="mt-5 rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando seu uso…</p> : failed || !dashboard ? <p role="alert" className="mt-5 rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar seus indicadores.</p> : <>
      <section aria-label="Indicadores pessoais do gestor" className="mt-5 grid gap-px overflow-hidden rounded-2xl bg-[#32605a] sm:grid-cols-3">{metrics.map((item) => { const value = metric(dashboard, item.id); const delta = deltaText(value, metric(dashboard, item.id, true), item.id); const Icon = delta.direction === 'up' ? ArrowUpRight : delta.direction === 'down' ? ArrowDownRight : ArrowRight; return <article key={item.id} className="bg-[#003b37] p-5 text-white sm:p-6"><div className="flex items-center gap-2 text-sm text-white/75"><item.icon size={16} className="text-maestro-yellow" aria-hidden="true"/>{item.title}</div><p className="mt-3 font-poppins text-3xl font-semibold tracking-tight">{display(value, item.id)}</p><p className="mt-2 flex items-center gap-1.5 text-xs text-[#d6e2b9]"><Icon size={14} aria-hidden="true"/>{delta.text}</p></article>; })}</section>
      <section aria-labelledby="my-usage-details" className="mt-8"><h2 id="my-usage-details" className="font-poppins text-2xl font-semibold text-maestro-navy">Detalhes do meu uso</h2>{chartFailures.length > 0 && <p role="status" className="mt-2 text-sm text-amber-800">Alguns gráficos não puderam ser carregados ({chartFailures.join(', ')}).</p>}
        {chartFailures.includes('calendário') ? <p className="mt-5 rounded-xl bg-white p-5 text-sm text-rose-700">Não foi possível carregar tokens e calendário.</p> : <><ManagerTokensTrend days={days}/><ManagerUsageCalendar days={days}/></>}
        {chartFailures.includes('ferramentas') ? <p className="mt-5 rounded-xl bg-white p-5 text-sm text-rose-700">Não foi possível carregar ferramentas e modelos.</p> : <ManagerToolTreemap usage={models}/>}
        {chartFailures.includes('chamadas') ? <p className="mt-5 rounded-xl bg-white p-5 text-sm text-rose-700">Não foi possível carregar chamadas por mês.</p> : <ManagerMonthlyCalls months={monthlyCalls} audience="pessoais"/>}
      </section>
    </>}
    {companyId && <PersonalTaskTimePanel companyId={companyId} startMonth={currentRange.inicio} endMonth={chartEnd} />}
  </main></AppShell>;
}
