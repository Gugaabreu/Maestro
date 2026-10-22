import { Activity, CalendarRange, Download, Info, RefreshCw, ShieldCheck } from 'lucide-react';
import { useCallback, useMemo, useState } from 'react';
import { CollaboratorAiProfile } from '../../components/analytics/CollaboratorAiProfile';
import { AppShell } from '../../components/layout/AppShell';
import { dashboardFailure, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { useDashboardFilterOptions } from '../../hooks/useDashboardFilterOptions';
import {
  getCollaboratorDashboard, getCollaboratorDashboardFilterOptions, type DashboardFilters, type DashboardPeriod,
} from '../../services/dashboards';
import { downloadDashboardCsv } from '../../services/dashboardCsv';
import { useAuthStore } from '../../store/authStore';

const periods: Array<{ value: DashboardPeriod; label: string }> = [
  { value: 'BIMONTHLY', label: 'Bimestre (2 meses)' },
  { value: 'QUARTERLY', label: 'Trimestre (3 meses)' },
  { value: 'SEMESTERLY', label: 'Semestre (6 meses)' },
];

export function CollaboratorDashboard() {
  const user = useAuthStore((state) => state.user);
  const [period, setPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const [toolId, setToolId] = useState('');
  const filterOptions = useDashboardFilterOptions(getCollaboratorDashboardFilterOptions);
  const filters = { period, ...(toolId ? { toolId } : {}) };
  const load = useCallback(
    (requestFilters: DashboardFilters, signal?: AbortSignal) => getCollaboratorDashboard(requestFilters, signal),
    [],
  );
  const { dashboard, error, loading, retry } = useDashboardQuery(load, filters);
  const firstName = useMemo(() => user?.name.trim().split(/\s+/)[0] ?? '', [user?.name]);
  const failure = error ? dashboardFailure(error, true) : null;
  const toolFailure = filterOptions.error ? dashboardFailure(filterOptions.error, true) : null;
  const selectedTool = filterOptions.options.tools.find((tool) => tool.id === toolId);

  if (!user) return null;

  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-[1400px] pb-10">
        <header className="flex flex-col justify-between gap-5 lg:flex-row lg:items-end">
          <div>
            <p className="text-sm font-semibold text-maestro-teal">Seu espaço pessoal</p>
            <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy sm:text-4xl">Olá, {firstName}</h1>
            <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">Acompanhe os indicadores do seu uso de IA no período e compare com o intervalo anterior.</p>
          </div>
          <div className="flex items-center gap-2 self-start rounded-full border border-emerald-100 bg-emerald-50 px-3 py-2 text-xs font-medium text-emerald-800 lg:self-auto">
            <ShieldCheck size={16} aria-hidden="true" /> Visão privada do seu perfil
          </div>
        </header>

        <section aria-labelledby="period-title" className="mt-7 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:p-5">
          <div className="flex items-center gap-3">
            <CalendarRange size={20} className="text-maestro-teal" aria-hidden="true" />
            <div><h2 id="period-title" className="text-sm font-semibold text-maestro-navy">Filtros da análise</h2><p className="text-xs text-slate-500">A comparação com o período anterior é automática e todo o perfil usa o mesmo recorte.</p></div>
          </div>
          <div className="mt-4 grid gap-4 sm:grid-cols-2">
            <label className="text-xs font-semibold text-slate-600" htmlFor="collaborator-period">Período
              <select id="collaborator-period" value={period} onChange={(event) => setPeriod(event.target.value as DashboardPeriod)} className="mt-1 block min-h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm font-normal text-slate-700">
                {periods.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
              </select>
            </label>
            <label className="text-xs font-semibold text-slate-600" htmlFor="collaborator-tool">Ferramenta de IA
              <select id="collaborator-tool" value={toolId} onChange={(event) => setToolId(event.target.value)}
                disabled={filterOptions.loading || Boolean(toolFailure)}
                className="mt-1 block min-h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm font-normal text-slate-700 disabled:bg-slate-50">
                <option value="">{filterOptions.loading ? 'Carregando ferramentas…' : 'Todas as ferramentas autorizadas'}</option>
                {filterOptions.options.tools.map((tool) => <option key={tool.id} value={tool.id}>{tool.name}{tool.provider ? ` · ${tool.provider}` : ''}</option>)}
              </select>
            </label>
          </div>
          {toolFailure && <div role="alert" className="mt-3 flex flex-wrap items-center gap-2 text-xs text-rose-700">
            <span>Não foi possível carregar as ferramentas autorizadas: {toolFailure.message}</span>
            {toolFailure.retry && <button type="button" onClick={filterOptions.retry} className="font-semibold underline">Tentar novamente</button>}
          </div>}
        </section>

        <div className="mt-5 flex items-start gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs leading-5 text-slate-600">
          <Info size={15} className="mt-0.5 shrink-0 text-maestro-teal" aria-hidden="true" />
          <p>Zero é um resultado válido. Quando a fonte não trouxer dados ou o cálculo não puder ser concluído, o painel informa isso sem substituir a ausência por zero.</p>
        </div>

        <section aria-labelledby="metrics-title" className="mt-6">
          <h2 id="metrics-title" className="mb-3 flex items-center gap-2 font-poppins text-lg font-semibold text-maestro-navy"><Activity size={19} aria-hidden="true" /> Seu perfil pessoal</h2>
          {loading ? (
            <div role="status" className="rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm"><RefreshCw className="mx-auto animate-spin text-maestro-teal" size={22} aria-hidden="true" /><p className="mt-3 text-sm font-semibold text-maestro-navy">Carregando indicadores</p></div>
          ) : failure ? (
            <div role="alert" className="flex flex-col gap-3 rounded-2xl border border-rose-200 bg-white p-5 shadow-sm sm:flex-row sm:items-center sm:justify-between"><div><p className="text-sm font-semibold text-rose-800">{failure.title}</p><p className="mt-1 text-sm text-slate-600">{failure.message}</p></div>{failure.retry && <button type="button" onClick={() => void retry()} className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-maestro-navy px-4 text-sm font-semibold text-white"><RefreshCw size={15} aria-hidden="true" /> Tentar novamente</button>}</div>
          ) : dashboard ? <>
            <div className="mb-3 flex justify-end">
              <button type="button" onClick={() => downloadDashboardCsv({
                ...dashboard,
                metrics: dashboard.metrics.filter((metric) => ['MET-01', 'MET-03', 'MET-04'].includes(metric.metricId)),
              }, {
                view: 'Dashboard individual do colaborador',
                scope: 'Somente o colaborador autenticado',
                companyId: user.company?.id,
                companyName: user.company?.name,
                ...(toolId ? { toolId, toolName: selectedTool?.name } : {}),
              })} className="inline-flex min-h-10 items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 text-sm font-semibold text-maestro-navy hover:bg-slate-50">
                <Download size={16} aria-hidden="true" /> Baixar meus indicadores em CSV
              </button>
            </div>
            <CollaboratorAiProfile data={dashboard} />
          </> : null}
        </section>
      </section>
    </AppShell>
  );
}
