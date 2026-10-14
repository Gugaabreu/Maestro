import { Activity, CalendarRange, CheckCircle2, CircleAlert, RefreshCw, ShieldCheck, Sparkles } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { ApiError } from '../../services/api';
import type { DashboardData, DashboardMetric, DashboardPeriod } from '../../services/dashboards';

const periods: Array<{ value: DashboardPeriod; label: string }> = [
  { value: 'BIMONTHLY', label: 'Bimestre' },
  { value: 'QUARTERLY', label: 'Trimestre' },
  { value: 'SEMESTERLY', label: 'Semestre' },
];

const metrics: Array<{
  id: keyof DashboardData['metrics'];
  title: string;
  description: string;
  icon: typeof Activity;
  format: (value: number) => string;
}> = [
  {
    id: 'aiCalls', title: 'Chamadas de IA', icon: Activity,
    description: 'Volume de chamadas registrado no escopo autorizado.',
    format: (value) => new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(value),
  },
  {
    id: 'tokensPerCall', title: 'Tokens por chamada', icon: Sparkles,
    description: 'Média de tokens consumidos por chamada.',
    format: (value) => new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(value),
  },
  {
    id: 'successRate', title: 'Taxa de sucesso', icon: CheckCircle2,
    description: 'Percentual de chamadas concluídas com sucesso.',
    format: (value) => `${new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(value)}%`,
  },
];

type DashboardLoader = (period: DashboardPeriod, signal?: AbortSignal) => Promise<DashboardData>;

interface ScopedDashboardProps {
  eyebrow: string;
  title: string;
  description: string;
  scopeLabel: string;
  load: DashboardLoader;
}

function errorContent(error: unknown) {
  if (error instanceof ApiError && error.status === 401) {
    return { title: 'Sessão expirada', message: 'Entre novamente para consultar os indicadores.', retry: false };
  }
  if (error instanceof ApiError && error.status === 403) {
    return { title: 'Acesso negado', message: 'Seu perfil não possui acesso a este escopo de indicadores.', retry: false };
  }
  if (error instanceof ApiError && [400, 422].includes(error.status)) {
    return { title: 'Filtro inválido', message: error.message, retry: false };
  }
  return {
    title: 'Não foi possível carregar o painel',
    message: error instanceof Error ? error.message : 'O serviço está indisponível. Tente novamente.',
    retry: true,
  };
}

function Metric({ metric, title, description, icon: Icon, format }: {
  metric: DashboardMetric;
  title: string;
  description: string;
  icon: typeof Activity;
  format: (value: number) => string;
}) {
  const available = metric.status === 'AVAILABLE' && metric.value !== null;
  return (
    <article className="rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between gap-3">
        <span className="flex h-11 w-11 items-center justify-center rounded-xl bg-maestro-teal/10 text-maestro-teal">
          <Icon size={20} aria-hidden="true" />
        </span>
        {metric.coveragePercent !== null && (
          <span className="rounded-full bg-slate-50 px-2.5 py-1 text-[11px] font-semibold text-slate-500">
            Cobertura {new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(metric.coveragePercent)}%
          </span>
        )}
      </div>
      <h2 className="mt-5 text-sm font-semibold text-slate-600">{title}</h2>
      <p className={`mt-1 font-poppins text-3xl font-semibold ${available ? 'text-maestro-navy' : 'text-slate-400'}`}>
        {available ? format(metric.value!) : 'Sem dados'}
      </p>
      <p className="mt-3 text-xs leading-5 text-slate-500">{description}</p>
      {!available && (
        <p className="mt-3 flex items-center gap-1.5 border-t border-slate-100 pt-3 text-xs text-slate-500">
          <CircleAlert size={14} aria-hidden="true" />
          {metric.status === 'INCONCLUSIVE' ? 'Resultado inconclusivo' : 'Fonte sem registros no período'}
        </p>
      )}
    </article>
  );
}

export function ScopedDashboard({ eyebrow, title, description, scopeLabel, load }: ScopedDashboardProps) {
  const [period, setPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const [dashboard, setDashboard] = useState<DashboardData | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);

  const loadDashboard = useCallback(async (signal?: AbortSignal) => {
    setLoading(true);
    setError(null);
    try {
      const result = await load(period, signal);
      if (!signal?.aborted) setDashboard(result);
    } catch (caughtError) {
      if (!signal?.aborted) {
        setDashboard(null);
        setError(caughtError);
      }
    } finally {
      if (!signal?.aborted) setLoading(false);
    }
  }, [load, period]);

  useEffect(() => {
    const controller = new AbortController();
    void loadDashboard(controller.signal);
    return () => controller.abort();
  }, [loadDashboard]);

  const failure = error ? errorContent(error) : null;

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
            <p className="text-xs text-slate-500">O filtro é enviado à API; o escopo vem da sessão.</p>
          </div>
        </div>
        <div role="group" aria-label="Selecionar período" className="inline-flex rounded-xl bg-slate-100 p-1">
          {periods.map((option) => (
            <button key={option.value} type="button" aria-pressed={period === option.value}
              onClick={() => setPeriod(option.value)}
              className={`rounded-lg px-3 py-2 text-xs font-semibold ${period === option.value ? 'bg-white text-maestro-navy shadow-sm' : 'text-slate-500'}`}>
              {option.label}
            </button>
          ))}
        </div>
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
          {failure.retry && (
            <button type="button" onClick={() => void loadDashboard()} className="mt-4 inline-flex min-h-10 items-center gap-2 rounded-lg bg-maestro-navy px-4 text-sm font-semibold text-white">
              <RefreshCw size={15} aria-hidden="true" /> Tentar novamente
            </button>
          )}
        </div>
      ) : dashboard ? (
        <>
          <p className="mt-5 text-xs text-slate-500">{dashboard.currentPeriod.label} · comparação: {dashboard.previousPeriod.label}</p>
          <div className="mt-3 grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            {metrics.map((definition) => <Metric key={definition.id} {...definition} metric={dashboard.metrics[definition.id]} />)}
          </div>
        </>
      ) : null}
    </section>
  );
}
