import { CalendarRange, Download, RefreshCw, ShieldCheck } from 'lucide-react';
import { useState } from 'react';
import { DashboardMetricGrid } from './DashboardMetricGrid';
import { DashboardRiskSignals } from './DashboardRiskSignals';
import { dashboardFailure, type DashboardLoader, useDashboardQuery } from '../../hooks/useDashboardQuery';
import type { DashboardPeriod } from '../../services/dashboards';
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
  allowDepartmentFilter?: boolean;
  selectedPeriod?: DashboardPeriod;
  onPeriodChange?: (period: DashboardPeriod) => void;
  exportContext: Omit<DashboardCsvContext, 'departmentId'>;
}

export function ScopedDashboard({
  eyebrow, title, description, scopeLabel, load, allowDepartmentFilter = false, selectedPeriod, onPeriodChange, exportContext,
}: ScopedDashboardProps) {
  const [localPeriod, setLocalPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const period = selectedPeriod ?? localPeriod;
  const [departmentDraft, setDepartmentDraft] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const filters = { period, ...(departmentId ? { departmentId } : {}) };
  const { dashboard, error, loading, retry } = useDashboardQuery(load, filters);
  const failure = error ? dashboardFailure(error) : null;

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

      <section aria-labelledby="dashboard-period-title" className="mt-7 flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-3">
          <CalendarRange size={20} className="text-maestro-teal" aria-hidden="true" />
          <div>
            <h2 id="dashboard-period-title" className="text-sm font-semibold text-maestro-navy">Período de análise</h2>
            <p className="text-xs text-slate-500">O período anterior de mesma duração é consultado automaticamente.</p>
          </div>
        </div>
        <label className="sr-only" htmlFor="dashboard-period">Período</label>
        <select id="dashboard-period" value={period} onChange={(event) => {
          const nextPeriod = event.target.value as DashboardPeriod;
          setLocalPeriod(nextPeriod);
          onPeriodChange?.(nextPeriod);
        }}
          className="min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700">
          {periods.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
        </select>
      </section>

      {allowDepartmentFilter && (
        <form className="mt-4 flex flex-col gap-2 rounded-xl border border-slate-200 bg-white p-4 sm:flex-row sm:items-end"
          onSubmit={(event) => { event.preventDefault(); setDepartmentId(departmentDraft.trim()); }}>
          <label className="flex-1 text-xs font-semibold text-slate-600" htmlFor="dashboard-department">
            Departamento (opcional)
            <input id="dashboard-department" value={departmentDraft} onChange={(event) => setDepartmentDraft(event.target.value)}
              maxLength={64} placeholder="ID do departamento" className="mt-1 block min-h-10 w-full rounded-lg border border-slate-200 px-3 text-sm font-normal" />
          </label>
          <button type="submit" className="min-h-10 rounded-lg bg-maestro-navy px-4 text-sm font-semibold text-white">Aplicar filtro</button>
          {departmentId && <button type="button" onClick={() => { setDepartmentDraft(''); setDepartmentId(''); }} className="min-h-10 rounded-lg border border-slate-200 px-4 text-sm font-semibold text-slate-600">Limpar</button>}
          <p className="basis-full text-xs text-slate-500">O backend valida se seu perfil pode consultar esse departamento.</p>
        </form>
      )}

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
              ...(departmentId ? { departmentId } : {}),
            })}
              className="inline-flex min-h-10 items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 text-sm font-semibold text-maestro-navy hover:bg-slate-50">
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
