import {
  Activity, ArrowDownRight, ArrowUpRight, BadgeDollarSign, CheckCircle2, CircleHelp, CircleDollarSign, Gauge,
  Minus, ShieldAlert, Sparkles, TriangleAlert, UsersRound,
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import type { DashboardData, DashboardMetric, MetricSnapshot } from '../../services/dashboards';
import { deriveMetricTrend } from './dashboardInsights';

const definitions: Record<string, { title: string; description: string; icon: LucideIcon }> = {
  'MET-01': { title: 'Chamadas de IA', description: 'Quantidade de chamadas registradas no período.', icon: Activity },
  'MET-02': { title: 'Adoção de IA', description: 'Percentual de pessoas elegíveis que utilizaram IA.', icon: UsersRound },
  'MET-03': { title: 'Tokens por chamada', description: 'Média de tokens de entrada e saída por chamada.', icon: Sparkles },
  'MET-04': { title: 'Chamadas bem-sucedidas', description: 'Percentual de chamadas concluídas com sucesso.', icon: CheckCircle2 },
  'MET-05': { title: 'Custo total', description: 'Custo de IA apurado no período.', icon: CircleDollarSign },
  'MET-06': { title: 'Custo por chamada', description: 'Custo médio por chamada de IA.', icon: BadgeDollarSign },
  'MET-07': { title: 'Orçamento consumido', description: 'Percentual do orçamento utilizado.', icon: Gauge },
  'MET-08': { title: 'Custo sem modelo', description: 'Parcela do custo sem identificação de modelo.', icon: CircleHelp },
  'MET-09': { title: 'Chamadas fora das regras de uso', description: 'Chamadas identificadas fora das políticas vigentes.', icon: ShieldAlert },
  'MET-10': { title: 'Alertas de segurança', description: 'Eventos de segurança identificados no período.', icon: TriangleAlert },
};

function formatValue(metric: MetricSnapshot | null) {
  if (!metric) return 'Não retornado';
  if (metric.status === 'INCONCLUSIVO' || metric.valor === null) return 'Inconclusivo';
  const value = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 }).format(metric.valor);
  if (metric.unidade.includes('PERCENTUAL')) return `${value}%`;
  if (metric.unidade === 'USD') return `US$ ${value}`;
  if (metric.unidade === 'USD_POR_CHAMADA') return `${value} US$/chamada`;
  if (metric.unidade === 'CHAMADAS') return `${value} chamadas`;
  if (metric.unidade === 'TOKENS_POR_CHAMADA') return `${value} tokens/chamada`;
  if (metric.unidade === 'EVENTOS_POR_10000_CHAMADAS') return `${value} eventos por 10.000 chamadas`;
  return value;
}

function MetricCard({ metric, data, showTrend }: { metric: DashboardMetric; data: DashboardData; showTrend: boolean }) {
  const definition = definitions[metric.metricId];
  if (!definition) return null;
  const Icon = definition.icon;
  const current = metric.atual;
  const currentValueIsValid = current?.status === 'CONCLUSIVO' && current.valor !== null;
  const metricState = !current ? 'ABSENT' : currentValueIsValid ? 'CONCLUSIVE' : 'INCONCLUSIVE';
  const priorValue = formatValue(metric.anterior);
  const coverageLabel = current
    ? current.cobertura.percentual !== null
      ? `Cobertura ${new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(current.cobertura.percentual)}%`
      : `${current.cobertura.comDadosObrigatorios} de ${current.cobertura.total} registros com dados obrigatórios`
    : null;
  const trend = deriveMetricTrend(metric, data.formulaVersion, data.previousFormulaVersion);
  const TrendIcon = trend.direction === 'increase' ? ArrowUpRight
    : trend.direction === 'decrease' ? ArrowDownRight
      : trend.direction === 'same' ? Minus : CircleHelp;

  return (
    <article data-metric-id={metric.metricId} data-metric-state={metricState}
      data-metric-value={currentValueIsValid ? String(current.valor) : undefined}
      className="flex min-h-52 flex-col rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between gap-3">
        <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-maestro-teal/10 text-maestro-teal">
          <Icon size={19} aria-hidden="true" />
        </span>
        {coverageLabel && (
          <span className="rounded-full bg-slate-100 px-2.5 py-1 text-[10px] font-semibold text-slate-500">
            {coverageLabel}
          </span>
        )}
      </div>
      <h2 className="mt-5 text-sm font-semibold text-slate-600">{definition.title}</h2>
      <p className={`mt-1 font-poppins text-3xl font-semibold tracking-tight ${currentValueIsValid ? 'text-maestro-navy' : 'text-slate-400'}`}>
        {formatValue(current)}
      </p>
      <p className="mt-2 text-xs leading-5 text-slate-500">{definition.description}</p>
      {showTrend && (
        <p className={`mt-2 flex items-start gap-1.5 text-xs leading-5 ${trend.available ? 'text-slate-600' : 'text-slate-400'}`}>
          <TrendIcon size={14} className="mt-0.5 shrink-0" aria-hidden="true" />
          <span>{trend.text}</span>
        </p>
      )}
      {current && !currentValueIsValid && (
        <p className="mt-2 text-xs text-amber-700">
          {current.cobertura.total === 0 ? 'Sem registros válidos suficientes neste período.' : 'Não foi possível concluir este indicador.'}
          {current.cobertura.observacao ? ` ${current.cobertura.observacao}` : ''}
        </p>
      )}
      <div className="mt-auto border-t border-slate-100 pt-3 text-xs text-slate-500">
        Período anterior: <span className="font-semibold text-slate-700">{priorValue}</span>
        <span className="block text-[10px] text-slate-400">{data.previousPeriod.label} · fórmula {data.previousFormulaVersion}</span>
      </div>
    </article>
  );
}

export function DashboardMetricGrid({ data, metricIds, showTrends = false }: { data: DashboardData; metricIds?: readonly string[]; showTrends?: boolean }) {
  const expectedMetricIds = metricIds ?? Object.keys(definitions);
  const metrics = expectedMetricIds
    .filter((metricId) => definitions[metricId])
    .map((metricId) => data.metrics.find((metric) => metric.metricId === metricId)
      ?? { metricId, atual: null, anterior: null });

  if (metrics.length === 0) {
    return (
      <div role="status" className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-600">
        Não há indicadores disponíveis para este escopo e período.
      </div>
    );
  }

  return (
    <>
      <p className="mb-3 text-xs text-slate-500">
        {data.currentPeriod.label} · comparação: {data.previousPeriod.label} · fórmula {data.formulaVersion}
      </p>
      <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        {metrics.map((metric) => <MetricCard key={metric.metricId} metric={metric} data={data} showTrend={showTrends} />)}
      </div>
    </>
  );
}
