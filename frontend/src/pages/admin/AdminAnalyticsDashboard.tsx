import { useEffect, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { dashboardFailure } from '../../hooks/useDashboardQuery';
import {
  getAdminDashboard, getAdminDashboardFilterOptions, type DashboardData,
  type DashboardFilterOption, type MetricSnapshot,
} from '../../services/dashboards';
import { listDepartments, type DepartmentRecord } from '../../services/departments';
import { useAuthStore } from '../../store/authStore';

type MonthPoint = { month: string; calls: MetricSnapshot | null; tokens: MetricSnapshot | null };

function shiftMonth(month: string, offset: number) {
  const [year, number] = month.split('-').map(Number);
  return new Date(Date.UTC(year, number - 1 + offset, 1)).toISOString().slice(0, 7);
}

function metric(data: DashboardData, id: string, previous: boolean) {
  const item = data.metrics.find((entry) => entry.metricId === id);
  return (previous ? item?.anterior : item?.atual) ?? null;
}

export async function loadSeries(referenceMonth: string, months: number, departmentId: string, toolId: string, signal: AbortSignal) {
  const requests = Array.from({ length: Math.ceil(months / 2) }, (_, index) =>
    getAdminDashboard({ period: 'MONTHLY', referenceMonth: shiftMonth(referenceMonth, -index * 2),
      ...(departmentId ? { departmentId } : {}), ...(toolId ? { toolId } : {}) }, signal));
  const pairs = await Promise.all(requests);
  return pairs.flatMap((data) => [
    { month: data.currentPeriod.from.slice(0, 7), calls: metric(data, 'MET-01', false), tokens: metric(data, 'MET-03', false) },
    { month: data.previousPeriod.from.slice(0, 7), calls: metric(data, 'MET-01', true), tokens: metric(data, 'MET-03', true) },
  ]).slice(0, months).reverse();
}

function MonthBars({ points, kind }: { points: MonthPoint[]; kind: 'calls' | 'tokens' }) {
  const title = kind === 'calls' ? 'Chamadas de IA' : 'Tokens por chamada';
  const values = points.map((point) => point[kind]?.status === 'CONCLUSIVO' ? point[kind]?.valor : null);
  const maximum = Math.max(1, ...values.map((value) => value ?? 0));
  const ceiling = Math.ceil(maximum / 5) * 5;
  const format = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: kind === 'calls' ? 0 : 1 });
  return <section className="min-w-0 rounded-2xl bg-white p-5 sm:p-6" aria-label={title}>
    <div className="flex items-baseline justify-between gap-2"><h3 className="font-poppins text-lg font-semibold text-maestro-navy">{title}</h3><span className="text-[11px] uppercase tracking-wider text-slate-400">por mês</span></div>
    <div className="mt-6 flex h-64 gap-3" role="img" aria-label={`${title}: ${points.map((point, index) => `${point.month} ${values[index] === null ? 'inconclusivo' : format.format(values[index]!)}`).join('; ')}`}>
      <div className="flex w-12 shrink-0 flex-col justify-between pb-7 text-right text-[11px] tabular-nums text-slate-400"><span>{format.format(ceiling)}</span><span>{format.format(ceiling / 2)}</span><span>0</span></div>
      <div className="relative flex min-w-0 flex-1 items-end justify-around border-b border-slate-200 pb-7">
        <div className="pointer-events-none absolute inset-x-0 top-0 border-t border-dashed border-slate-200"/>
        <div className="pointer-events-none absolute inset-x-0 top-[calc(50%-14px)] border-t border-dashed border-slate-200"/>
        {points.map((point, index) => <div key={point.month} className="relative z-10 flex h-full min-w-0 flex-1 flex-col items-center justify-end px-1">
          {values[index] === null ? <span className="mb-1 text-[11px] text-slate-400">—</span> : <><strong className="mb-1 whitespace-nowrap text-[10px] font-semibold tabular-nums text-maestro-navy sm:text-xs">{format.format(values[index]!)}</strong><div className="w-full max-w-11 rounded-t-md bg-[#ffbc11]" style={{ height: `${Math.max(values[index]! > 0 ? 2 : 0, values[index]! / ceiling * 100)}%` }}/></>}
          <span className="absolute -bottom-7 text-[11px] capitalize text-slate-500">{new Date(`${point.month}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', timeZone: 'UTC' }).replace('.', '')}</span>
        </div>)}
      </div>
    </div>
    {values.some((value) => value === null) && <p className="mt-4 text-xs text-slate-500">— indica dados insuficientes para calcular o indicador.</p>}
  </section>;
}

export function AdminAnalyticsDashboard() {
  const user = useAuthStore((state) => state.user);
  const previousMonth = new Date(new Date().getFullYear(), new Date().getMonth() - 1, 1);
  const lastCompleteMonth = `${previousMonth.getFullYear()}-${String(previousMonth.getMonth() + 1).padStart(2, '0')}`;
  const [referenceMonth, setReferenceMonth] = useState(lastCompleteMonth);
  const [months, setMonths] = useState(6);
  const [departmentId, setDepartmentId] = useState('');
  const [toolId, setToolId] = useState('');
  const [departments, setDepartments] = useState<DepartmentRecord[]>([]);
  const [tools, setTools] = useState<DashboardFilterOption[]>([]);
  const [points, setPoints] = useState<MonthPoint[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [filterError, setFilterError] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    async function loadFilters() {
      const [options, departmentPages] = await Promise.all([
        getAdminDashboardFilterOptions(controller.signal),
        (async () => {
          const all: DepartmentRecord[] = [];
          let page = 0; let totalPages = 1;
          while (page < totalPages) {
            const result = await listDepartments({ pagina: page, tamanho: 100, ordenarPor: 'nome', crescente: true }, controller.signal);
            all.push(...result.itens.filter((item) => item.ativo));
            totalPages = result.totalPaginas; page += 1;
          }
          return all;
        })(),
      ]);
      if (!controller.signal.aborted) { setTools(options.tools); setDepartments(departmentPages); }
    }
    void loadFilters().catch(() => { if (!controller.signal.aborted) setFilterError(true); });
    return () => controller.abort();
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true); setError(null); setPoints([]);
    void loadSeries(referenceMonth, months, departmentId, toolId, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setPoints(result); })
      .catch((failure: unknown) => { if (!controller.signal.aborted) setError(failure); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [referenceMonth, months, departmentId, toolId]);

  if (!user) return null;
  const failure = error ? dashboardFailure(error) : null;
  return <AppShell user={user}><main className="mx-auto max-w-[1200px] pb-12">
    <header><p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-maestro-teal">Análises / Dashboard</p><h1 className="mt-2 font-poppins text-4xl font-semibold tracking-tight text-maestro-navy">Os dados em perspectiva.</h1></header>
    <div className="mt-6 flex flex-wrap gap-3 rounded-2xl bg-white p-4">
      <label className="text-xs text-slate-600">Até o mês<input aria-label="Mês de referência do dashboard" type="month" max={lastCompleteMonth} value={referenceMonth} onChange={(event) => { if (event.target.value) setReferenceMonth(event.target.value); }} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"/></label>
      <label className="text-xs text-slate-600">Período<select aria-label="Período do dashboard" value={months} onChange={(event) => setMonths(Number(event.target.value))} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value={3}>3 meses</option><option value={6}>6 meses</option></select></label>
      <label className="text-xs text-slate-600">Departamento<select aria-label="Departamento do dashboard" value={departmentId} onChange={(event) => setDepartmentId(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="">Toda a empresa</option>{departments.map((item) => <option key={item.id} value={item.id}>{item.nome}</option>)}</select></label>
      <label className="text-xs text-slate-600">Ferramenta<select aria-label="Ferramenta do dashboard" value={toolId} onChange={(event) => setToolId(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="">Todas</option>{tools.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
      {filterError && <p role="alert" className="self-end text-xs text-rose-700">Não foi possível carregar todas as opções de filtro.</p>}
    </div>
    <section className="mt-8" aria-labelledby="usage-title"><div className="mb-4 flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">01.</span><h2 id="usage-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Como o uso está mudando?</h2></div>
      {loading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando evolução mensal…</p> : failure ? <div role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">{failure.message}</div> : <div className="grid gap-4 lg:grid-cols-2"><MonthBars points={points} kind="calls"/><MonthBars points={points} kind="tokens"/></div>}
    </section>
  </main></AppShell>;
}
