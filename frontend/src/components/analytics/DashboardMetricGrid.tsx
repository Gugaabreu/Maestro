import {
  Activity, BadgeDollarSign, CheckCircle2, CircleHelp, CircleDollarSign, Gauge,
  ShieldAlert, Sparkles, TriangleAlert, UsersRound,
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import type { DashboardData, DashboardMetric, MetricSnapshot } from '../../services/dashboards';

const definitions: Record<string, { title: string; description: string; icon: LucideIcon }> = {
  'MET-01': { title: 'Chamadas de IA', description: 'Quantidade de chamadas registradas no período.', icon: Activity },
  'MET-02': { title: 'Adoção de IA', description: 'Percentual de pessoas elegíveis que utilizaram IA.', icon: UsersRound },
  'MET-03': { title: 'Tokens por chamada', description: 'Média de tokens de entrada e saída por chamada.', icon: Sparkles },
  'MET-04': { title: 'Chamadas bem-sucedidas', description: 'Percentual de chamadas concluídas com sucesso.', icon: CheckCircle2 },
  'MET-05': { title: 'Custo total', description: 'Custo de IA apurado no período.', icon: CircleDollarSign },
  'MET-06': { title: 'Custo por chamada', description: 'Custo médio por chamada de IA.', icon: BadgeDollarSign },
  'MET-07': { title: 'Orçamento consumido', description: 'Percentual do orçamento utilizado.', icon: Gauge },
  'MET-08': { title: 'Custo sem modelo', description: 'Parcela do custo sem identificação de modelo.', icon: CircleHelp },
  'MET-09': { title: 'Uso fora da política', description: 'Chamadas identificadas fora das políticas vigentes.', icon: ShieldAlert },
  'MET-10': { title: 'Eventos de segurança', description: 'Eventos de segurança identificados no período.', icon: TriangleAlert },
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

function formatChange(
  current: MetricSnapshot | null,
  previous: MetricSnapshot | null,
  currentFormulaVersion: string,
  previousFormulaVersion: string,
) {
  if (!current || !previous
    || current.status !== 'CONCLUSIVO' || previous.status !== 'CONCLUSIVO'
    || current.valor === null || previous.valor === null
    || current.unidade !== previous.unidade
    || currentFormulaVersion !== previousFormulaVersion) return 'Comparação indisponível';

  const change = current.valor - previous.valor;
  if (change === 0) return 'Sem variação';

  const sign = change > 0 ? '+' : '−';
  const value = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 }).format(Math.abs(change));
  if (current.unidade.includes('PERCENTUAL')) return `${sign}${value} p.p.`;
  if (current.unidade === 'USD') return `${sign}US$ ${value}`;
  if (current.unidade === 'USD_POR_CHAMADA') return `${sign}${value} US$/chamada`;
  if (current.unidade === 'CHAMADAS') return `${sign}${value} chamadas`;
  if (current.unidade === 'TOKENS_POR_CHAMADA') return `${sign}${value} tokens/chamada`;
  if (current.unidade === 'EVENTOS_POR_10000_CHAMADAS') return `${sign}${value} eventos por 10.000 chamadas`;
  return `${sign}${value}`;
}

function MetricCard({ metric, data }: { metric: DashboardMetric; data: DashboardData }) {
  const definition = definitions[metric.metricId];
  if (!definition) return null;
  const Icon = definition.icon;
  const current = metric.atual;
  const currentValueIsValid = current?.status === 'CONCLUSIVO' && current.valor !== null;
  const priorValue = formatValue(metric.anterior);
  const currentCoverage = current?.cobertura.percentual;

  return (
    <article className="flex min-h-52 flex-col rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between gap-3">
        <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-maestro-teal/10 text-maestro-teal">
          <Icon size={19} aria-hidden="true" />
        </span>
        {currentCoverage !== null && currentCoverage !== undefined && (
          <span className="rounded-full bg-slate-100 px-2.5 py-1 text-[10px] font-semibold text-slate-500">
            Cobertura {new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(currentCoverage)}%
          </span>
        )}
      </div>
      <h2 className="mt-5 text-sm font-semibold text-slate-600">{definition.title}</h2>
      <p className={`mt-1 font-poppins text-3xl font-semibold tracking-tight ${currentValueIsValid ? 'text-maestro-navy' : 'text-slate-400'}`}>
        {formatValue(current)}
      </p>
      <p className="mt-2 text-xs leading-5 text-slate-500">{definition.description}</p>
      <p className="mt-3 text-xs text-slate-500">
        Variação vs. período anterior: <span className="font-semibold text-slate-700">
          {formatChange(current, metric.anterior, data.formulaVersion, data.previousFormulaVersion)}
        </span>
      </p>
      {current && !currentValueIsValid && (
        <p className="mt-2 text-xs text-amber-700">
          {current.cobertura.total === 0 ? 'Sem registros válidos suficientes neste período.' : 'A API não conseguiu concluir este indicador.'}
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

export function DashboardMetricGrid({ data }: { data: DashboardData }) {
  if (data.metrics.length === 0) {
    return (
      <div role="status" className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-600">
        A API não retornou indicadores para este escopo e período.
      </div>
    );
  }

  return (
    <>
      <p className="mb-3 text-xs text-slate-500">
        {data.currentPeriod.label} · comparação: {data.previousPeriod.label} · fórmula {data.formulaVersion}
      </p>
      <div className="grid gap-4 md:grid-cols-2 xl:grid-cols-3">
        {data.metrics.map((metric) => <MetricCard key={metric.metricId} metric={metric} data={data} />)}
      </div>
    </>
  );
}
