import {
  Activity, ArrowDownRight, ArrowRight, ArrowUpRight, CheckCircle2, CircleAlert, Sparkles,
} from 'lucide-react';
import type { LucideIcon } from 'lucide-react';
import type { DashboardData, DashboardMetric, MetricSnapshot } from '../../services/dashboards';

type ProfileMetricId = 'MET-01' | 'MET-03' | 'MET-04';

interface ProfileDefinition {
  metricId: ProfileMetricId;
  title: string;
  explanation: string;
  zeroText: string;
  increaseText: string;
  decreaseText: string;
  stableText: string;
  icon: LucideIcon;
}

const definitions: ProfileDefinition[] = [
  {
    metricId: 'MET-01',
    title: 'Chamadas de IA',
    explanation: 'Descreve o volume de chamadas registrado, sem inferir produtividade.',
    zeroText: 'Nenhuma chamada registrada',
    increaseText: 'Mais chamadas que no período anterior',
    decreaseText: 'Menos chamadas que no período anterior',
    stableText: 'Mesmo volume do período anterior',
    icon: Activity,
  },
  {
    metricId: 'MET-03',
    title: 'Tokens por chamada',
    explanation: 'Descreve a média de tokens das chamadas, sem avaliar qualidade ou competência.',
    zeroText: 'Média de 0 tokens por chamada',
    increaseText: 'Maior média que no período anterior',
    decreaseText: 'Menor média que no período anterior',
    stableText: 'Média estável em relação ao período anterior',
    icon: Sparkles,
  },
  {
    metricId: 'MET-04',
    title: 'Taxa de sucesso',
    explanation: 'Descreve a proporção de chamadas concluídas, sem avaliar desempenho profissional.',
    zeroText: '0% de sucesso registrado',
    increaseText: 'Taxa maior que no período anterior',
    decreaseText: 'Taxa menor que no período anterior',
    stableText: 'Taxa estável em relação ao período anterior',
    icon: CheckCircle2,
  },
];

function isConclusive(snapshot: MetricSnapshot | null): snapshot is MetricSnapshot & { valor: number } {
  return snapshot?.status === 'CONCLUSIVO' && snapshot.valor !== null;
}

function formatValue(snapshot: MetricSnapshot) {
  if (snapshot.valor === null) return '—';
  const value = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 }).format(snapshot.valor);
  if (snapshot.unidade.includes('PERCENTUAL')) return `${value}%`;
  if (snapshot.unidade === 'CHAMADAS') return `${value} chamadas`;
  if (snapshot.unidade === 'TOKENS_POR_CHAMADA') return `${value} tokens/chamada`;
  return `${value} ${snapshot.unidade}`;
}

function describeMetric(metric: DashboardMetric | undefined, definition: ProfileDefinition) {
  const current = metric?.atual ?? null;
  if (!current) {
    return { label: 'Dado ausente', detail: 'A API não retornou este indicador para o período.', icon: CircleAlert };
  }
  if (!isConclusive(current)) {
    return current.cobertura.total === 0
      ? { label: 'Sem dados no período', detail: 'A ausência de registros não foi tratada como zero.', icon: CircleAlert }
      : { label: 'Resultado inconclusivo', detail: current.cobertura.observacao ?? 'A cobertura não permite concluir o indicador.', icon: CircleAlert };
  }
  if (current.valor === 0) {
    return { label: definition.zeroText, detail: 'Zero confirmado pela API como valor válido.', icon: ArrowRight };
  }

  const previous = metric?.anterior ?? null;
  if (!isConclusive(previous)) {
    return { label: 'Sem comparação conclusiva', detail: 'O período anterior não possui um valor conclusivo.', icon: ArrowRight };
  }
  if (current.valor > previous.valor) {
    return { label: definition.increaseText, detail: `Período anterior: ${formatValue(previous)}.`, icon: ArrowUpRight };
  }
  if (current.valor < previous.valor) {
    return { label: definition.decreaseText, detail: `Período anterior: ${formatValue(previous)}.`, icon: ArrowDownRight };
  }
  return { label: definition.stableText, detail: `Período anterior: ${formatValue(previous)}.`, icon: ArrowRight };
}

function ProfileCard({ definition, metric, data }: {
  definition: ProfileDefinition;
  metric: DashboardMetric | undefined;
  data: DashboardData;
}) {
  const current = metric?.atual ?? null;
  const state = describeMetric(metric, definition);
  const Icon = definition.icon;
  const StateIcon = state.icon;
  const metricState = !current ? 'ABSENT' : isConclusive(current) ? 'CONCLUSIVE' : 'INCONCLUSIVE';

  return (
    <article data-metric-id={definition.metricId} data-metric-state={metricState}
      data-metric-value={isConclusive(current) ? String(current.valor) : undefined}
      className="flex min-h-72 flex-col rounded-3xl border border-white/10 bg-white/10 p-5 shadow-sm backdrop-blur-sm">
      <div className="flex items-start justify-between gap-3">
        <span className="flex h-11 w-11 items-center justify-center rounded-2xl bg-white/10 text-maestro-yellow">
          <Icon size={21} aria-hidden="true" />
        </span>
        {current?.cobertura.percentual !== null && current?.cobertura.percentual !== undefined && (
          <span className="rounded-full bg-white/10 px-2.5 py-1 text-[10px] font-semibold text-white/70">
            Cobertura {new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 }).format(current.cobertura.percentual)}%
          </span>
        )}
      </div>
      <h3 className="mt-5 text-sm font-semibold text-white/75">{definition.title}</h3>
      <p className="mt-1 font-poppins text-2xl font-semibold tracking-tight text-white">
        {current && isConclusive(current) ? formatValue(current) : '—'}
      </p>
      <div className="mt-4 flex items-start gap-2 rounded-2xl bg-white/10 p-3">
        <StateIcon className="mt-0.5 shrink-0 text-maestro-yellow" size={16} aria-hidden="true" />
        <div>
          <p className="text-sm font-semibold text-white">{state.label}</p>
          <p className="mt-1 text-xs leading-5 text-white/60">{state.detail}</p>
        </div>
      </div>
      <p className="mt-4 text-xs leading-5 text-white/55">{definition.explanation}</p>
      <p className="mt-auto pt-4 text-[10px] text-white/45">
        {data.currentPeriod.label} · fórmula {data.formulaVersion}
      </p>
    </article>
  );
}

export function CollaboratorAiProfile({ data }: { data: DashboardData }) {
  const metrics = new Map(data.metrics.map((metric) => [metric.metricId, metric]));

  return (
    <section aria-labelledby="continuous-profile-title" className="overflow-hidden rounded-3xl bg-maestro-navy p-6 text-white shadow-lg sm:p-8">
      <div className="max-w-3xl">
        <div className="flex items-center gap-2 text-sm font-medium text-white/65">
          <Sparkles size={16} className="text-maestro-yellow" aria-hidden="true" /> Perfil contínuo de uso de IA
        </div>
        <h2 id="continuous-profile-title" className="mt-3 font-poppins text-2xl font-semibold tracking-tight sm:text-3xl">
          Seu padrão no período selecionado
        </h2>
        <p className="mt-2 text-sm leading-6 text-white/65">
          Cada característica vem diretamente de uma métrica e da comparação com o período anterior. Não há score, ranking, recomendação ou avaliação de produtividade.
        </p>
      </div>
      <div className="mt-6 grid gap-4 lg:grid-cols-3">
        {definitions.map((definition) => (
          <ProfileCard
            key={definition.metricId}
            definition={definition}
            metric={metrics.get(definition.metricId)}
            data={data}
          />
        ))}
      </div>
    </section>
  );
}
