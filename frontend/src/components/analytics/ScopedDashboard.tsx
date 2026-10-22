import { CalendarRange, Download, RefreshCw, ShieldCheck, SlidersHorizontal } from 'lucide-react';
import { useEffect, useState } from 'react';
import { DashboardMetricGrid } from './DashboardMetricGrid';
import { DashboardRiskSignals } from './DashboardRiskSignals';
import { dashboardFailure, type DashboardLoader, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { type DashboardFilterOptionsLoader, useDashboardFilterOptions } from '../../hooks/useDashboardFilterOptions';
import type { DashboardFilterOption, DashboardPeriod } from '../../services/dashboards';
import { downloadDashboardCsv, type DashboardCsvContext } from '../../services/dashboardCsv';

const periods: Array<{ value: DashboardPeriod; label: string }> = [
  { value: 'BIMONTHLY', label: 'Bimestre (2 meses)' },
  { value: 'QUARTERLY', label: 'Trimestre (3 meses)' },
  { value: 'SEMESTERLY', label: 'Semestre (6 meses)' },
];

interface ScopedDashboardProps {
  eyebrow: string;
  title: string;
  description: string;
  scopeLabel: string;
  load: DashboardLoader;
  loadFilterOptions: DashboardFilterOptionsLoader;
  departmentOptions?: DashboardFilterOption[];
  departmentOptionsError?: string;
  selectedDepartmentId?: string;
  onDepartmentChange?: (departmentId: string) => void;
  selectedPeriod?: DashboardPeriod;
  onPeriodChange?: (period: DashboardPeriod) => void;
  exportContext: Omit<DashboardCsvContext, 'departmentId' | 'departmentName' | 'toolId' | 'toolName'>;
}

export function ScopedDashboard({
  eyebrow, title, description, scopeLabel, load, loadFilterOptions, departmentOptions,
  departmentOptionsError, selectedDepartmentId, onDepartmentChange, selectedPeriod,
  onPeriodChange, exportContext,
}: ScopedDashboardProps) {
  const [localPeriod, setLocalPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const period = selectedPeriod ?? localPeriod;
  const [localDepartmentId, setLocalDepartmentId] = useState('');
  const departmentId = selectedDepartmentId ?? localDepartmentId;
  const [toolId, setToolId] = useState('');
  const filterOptions = useDashboardFilterOptions(loadFilterOptions);
  const filters = {
    period,
    ...(departmentId ? { departmentId } : {}),
    ...(toolId ? { toolId } : {}),
  };
  const { dashboard, error, loading, retry } = useDashboardQuery(load, filters);
  const failure = error ? dashboardFailure(error) : null;
  const toolFailure = filterOptions.error ? dashboardFailure(filterOptions.error) : null;

  useEffect(() => {
    if (departmentId && departmentOptions && !departmentOptions.some((option) => option.id === departmentId)) {
      setLocalDepartmentId('');
      onDepartmentChange?.('');
    }
  }, [departmentId, departmentOptions, onDepartmentChange]);

  useEffect(() => {
    if (toolId && !filterOptions.loading && !filterOptions.options.tools.some((option) => option.id === toolId)) {
      setToolId('');
    }
  }, [filterOptions.loading, filterOptions.options.tools, toolId]);

  const selectedDepartment = departmentOptions?.find((option) => option.id === departmentId);
  const selectedTool = filterOptions.options.tools.find((option) => option.id === toolId);

  return (
    <section className="mx-auto max-w-[1400px] pb-10">
      <header className="flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
        <div>
          <p className="text-sm font-semibold text-maestro-teal">{eyebrow}</p>
          <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">{title}</h1>
          <p className="mt-2 max-w-3xl text-sm leading-6 text-slate-500">{description}</p>
        </div>
        <div className="flex items-center gap-2 self-start rounded-full border border-emerald-100 bg-emerald-50 px-3 py-2 text-xs font-medium text-emerald-800 sm:self-auto">
          <ShieldCheck size={16} aria-hidden="true" /> {scopeLabel}
        </div>
      </header>

      <section aria-labelledby="dashboard-filters-title" className="mt-7 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <div className="flex items-start gap-3">
          <SlidersHorizontal size={20} className="mt-0.5 text-maestro-teal" aria-hidden="true" />
          <div>
            <h2 id="dashboard-filters-title" className="text-sm font-semibold text-maestro-navy">Filtros da análise</h2>
            <p className="text-xs text-slate-500">Cada alteração atualiza todos os indicadores e sinais desta visão.</p>
          </div>
        </div>
        <div className="mt-4 grid gap-4 md:grid-cols-3">
          <label className="text-xs font-semibold text-slate-600" htmlFor="dashboard-period">
            Período
            <span className="mt-1 flex items-center gap-2">
              <CalendarRange size={16} className="text-slate-400" aria-hidden="true" />
              <select id="dashboard-period" value={period} onChange={(event) => {
                const nextPeriod = event.target.value as DashboardPeriod;
                setLocalPeriod(nextPeriod);
                onPeriodChange?.(nextPeriod);
              }} className="min-h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm font-normal text-slate-700">
                {periods.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
              </select>
            </span>
          </label>

          {departmentOptions !== undefined && (
            <label className="text-xs font-semibold text-slate-600" htmlFor="dashboard-department">
              Departamento
              <select id="dashboard-department" value={departmentId} onChange={(event) => {
                setLocalDepartmentId(event.target.value);
                onDepartmentChange?.(event.target.value);
              }} className="mt-1 block min-h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm font-normal text-slate-700">
                <option value="">Todos os departamentos autorizados</option>
                {departmentOptions.map((option) => <option key={option.id} value={option.id}>{option.name}</option>)}
              </select>
            </label>
          )}

          <label className="text-xs font-semibold text-slate-600" htmlFor="dashboard-tool">
            Ferramenta de IA
            <select id="dashboard-tool" value={toolId} onChange={(event) => setToolId(event.target.value)}
              disabled={filterOptions.loading || Boolean(toolFailure)}
              className="mt-1 block min-h-10 w-full rounded-lg border border-slate-200 bg-white px-3 text-sm font-normal text-slate-700 disabled:bg-slate-50">
              <option value="">{filterOptions.loading ? 'Carregando ferramentas…' : 'Todas as ferramentas autorizadas'}</option>
              {filterOptions.options.tools.map((option) => (
                <option key={option.id} value={option.id}>{option.name}{option.provider ? ` · ${option.provider}` : ''}</option>
              ))}
            </select>
          </label>
        </div>
        <p className="mt-3 text-xs text-slate-500">O período anterior de mesma duração é comparado automaticamente. Valores fora do seu escopo são recusados pela API.</p>
        {departmentOptionsError && <p role="alert" className="mt-3 text-xs text-rose-700">Não foi possível carregar os departamentos autorizados: {departmentOptionsError}</p>}
        {toolFailure && (
          <div role="alert" className="mt-3 flex flex-wrap items-center gap-2 text-xs text-rose-700">
            <span>Não foi possível carregar as ferramentas autorizadas: {toolFailure.message}</span>
            {toolFailure.retry && <button type="button" onClick={filterOptions.retry} className="font-semibold underline">Tentar novamente</button>}
          </div>
        )}
      </section>

      {loading ? (
        <div role="status" className="mt-5 rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
          <RefreshCw className="mx-auto animate-spin text-maestro-teal" size={22} aria-hidden="true" />
          <p className="mt-3 text-sm font-semibold text-maestro-navy">Carregando indicadores</p>
        </div>
      ) : failure ? (
        <div role="alert" className="mt-5 rounded-2xl border border-rose-200 bg-white p-5 shadow-sm">
          <p className="text-sm font-semibold text-rose-800">{failure.title}</p>
          <p className="mt-1 text-sm text-slate-600">{failure.message}</p>
          {failure.retry && <button type="button" onClick={() => void retry()} className="mt-4 inline-flex min-h-10 items-center gap-2 rounded-lg bg-maestro-navy px-4 text-sm font-semibold text-white"><RefreshCw size={15} aria-hidden="true" /> Tentar novamente</button>}
        </div>
      ) : dashboard ? (
        <div className="mt-5">
          <div className="mb-3 flex justify-end">
            <button type="button" onClick={() => downloadDashboardCsv(dashboard, {
              ...exportContext,
              ...(departmentId ? { departmentId, departmentName: selectedDepartment?.name } : {}),
              ...(toolId ? { toolId, toolName: selectedTool?.name } : {}),
            })} className="inline-flex min-h-10 items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 text-sm font-semibold text-maestro-navy hover:bg-slate-50">
              <Download size={16} aria-hidden="true" /> Baixar indicadores em CSV
            </button>
          </div>
          <DashboardRiskSignals data={dashboard} />
          <DashboardMetricGrid data={dashboard} showTrends />
        </div>
      ) : null}
    </section>
  );
}
