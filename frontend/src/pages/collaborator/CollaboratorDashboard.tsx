import {
  Activity, ArrowDownRight, ArrowUpRight, CalendarRange, CheckCircle2,
  CircleAlert, Info, RefreshCw, ShieldCheck, Sparkles,
} from 'lucide-react';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { ApiError } from '../../services/api';
import { useAuthStore } from '../../store/authStore';
import {
  getCollaboratorDashboard,
  type DashboardData,
  type DashboardMetric,
  type DashboardPeriod,
} from '../../services/dashboards';

const periods: Array<{ value: DashboardPeriod; label: string; shortLabel: string }> = [
  { value: 'BIMONTHLY', label: 'Bimestre', shortLabel: '2 meses' },
  { value: 'QUARTERLY', label: 'Trimestre', shortLabel: '3 meses' },
  { value: 'SEMESTERLY', label: 'Semestre', shortLabel: '6 meses' },
];

type MetricDefinition = {
  id: 'aiCalls' | 'tokensPerCall' | 'successRate';
  title: string;
  description: string;
  unitLabel: string;
  icon: typeof Activity;
  direction: 'higher' | 'lower' | 'context';
  format: (value: number) => string;
  formatDelta: (difference: number) => string;
};

const metricDefinitions: MetricDefinition[] = [
  {
    id: 'aiCalls',
    title: 'Chamadas de IA',
    description: 'Volume de chamadas registrado no período.',
    unitLabel: 'chamadas',
    icon: Activity,
    direction: 'context',
    format: (value) => new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(value),
    formatDelta: (difference) => `${difference > 0 ? '+' : ''}${new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(difference)} chamadas`,
  },
  {
    id: 'tokensPerCall',
    title: 'Tokens por chamada',
    description: 'Média de tokens consumidos por chamada.',
    unitLabel: 'tokens/chamada',
    icon: Sparkles,
    direction: 'lower',
    format: (value) => new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(value),
    formatDelta: (difference) => `${difference > 0 ? '+' : ''}${new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(difference)} tokens/chamada`,
  },
  {
    id: 'successRate',
    title: 'Taxa de sucesso',
    description: 'Percentual de chamadas concluídas com sucesso.',
    unitLabel: '%',
    icon: CheckCircle2,
    direction: 'higher',
    format: (value) => `${new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(value)}%`,
    formatDelta: (difference) => `${difference > 0 ? '+' : ''}${new Intl.NumberFormat('pt-BR', { minimumFractionDigits: 1, maximumFractionDigits: 1 }).format(difference)} p.p.`,
  },
];

function metricValue(metric: DashboardMetric, definition: MetricDefinition) {
  if (metric.status !== 'AVAILABLE' || metric.value === null) return 'Sem dados';
  return definition.format(metric.value);
}

function trendFor(metric: DashboardMetric, definition: MetricDefinition) {
  if (metric.status !== 'AVAILABLE' || metric.value === null || metric.previousValue === null) return null;
  const difference = metric.value - metric.previousValue;
  if (difference === 0) return { label: 'Sem variação', tone: 'neutral' as const, icon: null };

  if (definition.direction === 'context') {
    return {
      label: definition.formatDelta(difference), tone: 'neutral' as const,
      icon: difference > 0 ? ArrowUpRight : ArrowDownRight,
    };
  }

  const improved = definition.direction === 'higher' ? difference > 0 : difference < 0;
  return {
    label: definition.formatDelta(difference), tone: improved ? 'positive' as const : 'negative' as const,
    icon: difference > 0 ? ArrowUpRight : ArrowDownRight,
  };
}

function MetricCard({
  definition, metric, previousPeriodLabel,
}: {
  definition: MetricDefinition;
  metric: DashboardMetric;
  previousPeriodLabel: string;
}) {
  const Icon = definition.icon;
  const trend = trendFor(metric, definition);
  const unavailable = metric.status !== 'AVAILABLE' || metric.value === null;

  return (
    <article className="flex min-h-[228px] flex-col rounded-2xl border border-slate-200 bg-white p-5 shadow-sm transition hover:-translate-y-0.5 hover:shadow-md">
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

      <h2 className="mt-5 text-sm font-semibold text-slate-600">{definition.title}</h2>
      <p className={`mt-1 font-poppins text-3xl font-semibold tracking-tight ${unavailable ? 'text-slate-400' : 'text-maestro-navy'}`}>
        {metricValue(metric, definition)}
      </p>
      <p className="mt-1 text-xs text-slate-400">{unavailable ? 'Indicador indisponível neste período' : definition.unitLabel}</p>

      <div className="mt-auto border-t border-slate-100 pt-3">
        {trend ? (
          <div className={`flex items-center gap-1.5 text-xs font-semibold ${trend.tone === 'positive' ? 'text-emerald-700' : trend.tone === 'negative' ? 'text-rose-700' : 'text-slate-500'}`}>
            {trend.icon && <trend.icon size={15} aria-hidden="true" />}
            <span>{trend.label}</span>
            <span className="font-normal text-slate-400">vs. {previousPeriodLabel}</span>
          </div>
        ) : (
          <p className="flex items-center gap-1.5 text-xs text-slate-500">
            <CircleAlert size={14} aria-hidden="true" />
            {metric.status === 'INCONCLUSIVE' ? 'Resultado inconclusivo' : 'Sem dados suficientes para comparar'}
          </p>
        )}
      </div>
    </article>
  );
}

function LoadingState() {
  return (
    <div role="status" className="rounded-2xl border border-slate-200 bg-white p-8 text-center shadow-sm">
      <RefreshCw className="mx-auto animate-spin text-maestro-teal" size={22} aria-hidden="true" />
      <p className="mt-3 text-sm font-semibold text-maestro-navy">Carregando seus indicadores</p>
      <p className="mt-1 text-xs text-slate-500">Buscando os dados do seu perfil autenticado.</p>
    </div>
  );
}

function dashboardError(error: unknown) {
  if (error instanceof ApiError && error.status === 401) {
    return { title: 'Sessão expirada', message: 'Entre novamente para consultar seus indicadores.', retry: false };
  }
  if (error instanceof ApiError && error.status === 403) {
    return { title: 'Acesso negado', message: 'Seu perfil não possui acesso a este painel.', retry: false };
  }
  if (error instanceof ApiError && [400, 422].includes(error.status)) {
    return { title: 'Filtro inválido', message: error.message, retry: false };
  }
  return {
    title: 'Não foi possível carregar o painel',
    message: error instanceof Error ? error.message : 'Não foi possível carregar seus indicadores.',
    retry: true,
  };
}

export function CollaboratorDashboard() {
  const user = useAuthStore((state) => state.user);
  const [period, setPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const [dashboard, setDashboard] = useState<DashboardData | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);
  const loadDashboard = useCallback(async (signal?: AbortSignal) => {
    setLoading(true);
    setError(null);
    try {
      const data = await getCollaboratorDashboard({ period }, signal);
      if (!signal?.aborted) setDashboard(data);
    } catch (caughtError) {
      if (!signal?.aborted) {
        setDashboard(null);
        setError(caughtError);
      }
    } finally {
      if (!signal?.aborted) setLoading(false);
    }
  }, [period]);

  useEffect(() => {
    const controller = new AbortController();
    void loadDashboard(controller.signal);
    return () => controller.abort();
  }, [loadDashboard]);

  const firstName = useMemo(() => user?.name.trim().split(/\s+/)[0] ?? '', [user?.name]);
  const failure = error ? dashboardError(error) : null;

  if (!user) return null;

  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-[1400px] pb-10">
        <header className="flex flex-col justify-between gap-5 lg:flex-row lg:items-end">
          <div>
            <p className="text-sm font-semibold text-maestro-teal">Seu espaço pessoal</p>
            <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy sm:text-4xl">
              Olá, {firstName}
            </h1>
            <p className="mt-2 max-w-2xl text-sm leading-6 text-slate-500">
              Veja como você usa inteligência artificial e acompanhe seus indicadores ao longo do tempo.
            </p>
          </div>
          <div className="flex items-center gap-2 self-start rounded-full border border-emerald-100 bg-emerald-50 px-3 py-2 text-xs font-medium text-emerald-800 lg:self-auto">
            <ShieldCheck size={16} aria-hidden="true" />
            Visão privada do seu perfil
          </div>
        </header>

        <div className="mt-7 overflow-hidden rounded-3xl bg-maestro-navy p-6 text-white shadow-lg sm:p-8">
          <div className="grid gap-6 md:grid-cols-[1fr_auto] md:items-center">
            <div className="max-w-2xl">
              <div className="flex items-center gap-2 text-sm font-medium text-white/65">
                <Sparkles size={16} className="text-maestro-yellow" aria-hidden="true" />
                Seu perfil de uso de IA
              </div>
              <h2 className="mt-3 font-poppins text-2xl font-semibold tracking-tight sm:text-3xl">Acompanhe seu próprio ritmo</h2>
              <p className="mt-2 text-sm leading-6 text-white/65">
                Seus indicadores mostram volume de uso, consumo médio e chamadas concluídas com sucesso. Eles não exibem o conteúdo dos seus prompts ou respostas.
              </p>
            </div>
            <div className="flex h-20 w-20 items-center justify-center rounded-3xl bg-white/10 text-maestro-yellow md:mr-5">
              <Activity size={34} strokeWidth={1.6} aria-hidden="true" />
            </div>
          </div>
        </div>

        <section aria-labelledby="period-title" className="mt-7 flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:flex-row sm:items-center sm:justify-between sm:p-5">
          <div className="flex items-start gap-3">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-slate-100 text-slate-600">
              <CalendarRange size={19} aria-hidden="true" />
            </span>
            <div>
              <h2 id="period-title" className="text-sm font-semibold text-maestro-navy">Período de análise</h2>
              <p className="mt-0.5 text-xs text-slate-500">Compare com o período anterior de mesma duração.</p>
            </div>
          </div>
          <div role="group" aria-label="Selecionar período" className="inline-flex w-full rounded-xl bg-slate-100 p-1 sm:w-auto">
            {periods.map((option) => (
              <button
                key={option.value}
                type="button"
                aria-pressed={period === option.value}
                onClick={() => setPeriod(option.value)}
                className={`flex-1 rounded-lg px-3 py-2 text-xs font-semibold transition sm:flex-none sm:px-4 ${period === option.value ? 'bg-white text-maestro-navy shadow-sm' : 'text-slate-500 hover:text-maestro-navy'}`}
              >
                <span className="block">{option.label}</span>
                <span className={`mt-0.5 block text-[10px] font-medium ${period === option.value ? 'text-maestro-teal' : 'text-slate-400'}`}>{option.shortLabel}</span>
              </button>
            ))}
          </div>
        </section>

        <div className="mt-5 flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
          <h2 className="font-poppins text-lg font-semibold text-maestro-navy">Seus indicadores</h2>
          {dashboard && !loading && (
            <p className="text-xs text-slate-500">
              {dashboard.currentPeriod.label} <span className="px-1 text-slate-300">·</span> comparação: {dashboard.previousPeriod.label}
            </p>
          )}
        </div>

        {loading ? <div className="mt-4"><LoadingState /></div> : failure ? (
          <div role="alert" className="mt-4 flex flex-col items-start gap-3 rounded-2xl border border-rose-200 bg-white p-5 shadow-sm sm:flex-row sm:items-center sm:justify-between">
            <div>
              <p className="text-sm font-semibold text-rose-800">{failure.title}</p>
              <p className="mt-1 text-sm text-slate-600">{failure.message}</p>
            </div>
            {failure.retry && (
              <button type="button" onClick={() => void loadDashboard()} className="inline-flex min-h-10 items-center gap-2 rounded-lg bg-maestro-navy px-4 text-sm font-semibold text-white transition hover:bg-maestro-teal">
                <RefreshCw size={15} aria-hidden="true" /> Tentar novamente
              </button>
            )}
          </div>
        ) : dashboard ? (
          <div className="mt-4 grid gap-4 md:grid-cols-2 xl:grid-cols-3">
            {metricDefinitions.map((definition) => (
              <MetricCard
                key={definition.id}
                definition={definition}
                metric={dashboard.metrics[definition.id]}
                previousPeriodLabel={dashboard.previousPeriod.label}
              />
            ))}
          </div>
        ) : null}

        <div className="mt-5 flex items-start gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-3 text-xs leading-5 text-slate-600">
          <Info size={15} className="mt-0.5 shrink-0 text-maestro-teal" aria-hidden="true" />
          <p>
            Chamadas e tokens ajudam a descrever seu uso; a taxa de sucesso mostra a proporção de chamadas concluídas. Quando faltar informação, o painel indicará isso sem tratar ausência como zero.
          </p>
        </div>
      </section>
    </AppShell>
  );
}
