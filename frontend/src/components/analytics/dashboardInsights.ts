import type { DashboardData, DashboardMetric, MetricSnapshot } from '../../services/dashboards';

export type RiskSignalState = 'risk' | 'warning' | 'critical' | 'clear' | 'unknown';

export interface DashboardRiskSignal {
  metricId: 'MET-07' | 'MET-09' | 'MET-10';
  title: string;
  rule: string;
  state: RiskSignalState;
  result: string;
  coverage: string;
}

export interface MetricTrend {
  available: boolean;
  direction: 'increase' | 'decrease' | 'same' | 'unknown';
  text: string;
}

const numberFormat = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
const budgetWarningThreshold = 70;
const budgetCriticalThreshold = 90;

function formatValue(snapshot: MetricSnapshot | null) {
  if (!snapshot) return 'não retornado';
  if (snapshot.status !== 'CONCLUSIVO' || snapshot.valor === null) return 'inconclusivo';
  const value = numberFormat.format(snapshot.valor);
  if (snapshot.unidade.includes('PERCENTUAL')) return `${value}%`;
  if (snapshot.unidade === 'USD') return `US$ ${value}`;
  if (snapshot.unidade === 'USD_POR_CHAMADA') return `${value} US$/chamada`;
  if (snapshot.unidade === 'CHAMADAS') return `${value} chamadas`;
  if (snapshot.unidade === 'TOKENS_POR_CHAMADA') return `${value} tokens/chamada`;
  if (snapshot.unidade === 'EVENTOS_POR_10000_CHAMADAS') return `${value} eventos por 10.000 chamadas`;
  return `${value} ${snapshot.unidade.toLowerCase().replaceAll('_', ' ')}`;
}

function coverageText(snapshot: MetricSnapshot | null) {
  if (!snapshot) return 'Cobertura indisponível';
  const { cobertura } = snapshot;
  if (cobertura.percentual !== null) return `Cobertura ${numberFormat.format(cobertura.percentual)}%`;
  return `${cobertura.comDadosObrigatorios} de ${cobertura.total} registros com dados obrigatórios`;
}

function assessThreshold(metric: DashboardMetric | undefined, metricId: DashboardRiskSignal['metricId'], title: string, rule: string): DashboardRiskSignal {
  const snapshot = metric?.atual ?? null;
  if (!snapshot || snapshot.status !== 'CONCLUSIVO' || snapshot.valor === null) {
    const reason = snapshot ? 'Resultado inconclusivo neste período' : 'Indicador indisponível neste período';
    return { metricId, title, rule, state: 'unknown', result: reason, coverage: coverageText(snapshot) };
  }

  if (snapshot.valor < 0) {
    return { metricId, title, rule, state: 'unknown', result: 'Não foi possível apresentar este valor', coverage: coverageText(snapshot) };
  }

  if (metricId === 'MET-07') {
    const state = snapshot.valor >= budgetCriticalThreshold
      ? 'critical'
      : snapshot.valor >= budgetWarningThreshold ? 'warning' : 'clear';
    const label = state === 'critical' ? 'nível crítico'
      : state === 'warning' ? 'nível de aviso' : 'dentro do limite esperado';
    return { metricId, title, rule, state, result: `${formatValue(snapshot)} — ${label}`, coverage: coverageText(snapshot) };
  }

  const isRisk = snapshot.valor > 0;
  const result = `${formatValue(snapshot)} — ${isRisk ? 'ocorrência identificada' : 'nenhuma ocorrência identificada'}`;
  return { metricId, title, rule, state: isRisk ? 'risk' : 'clear', result, coverage: coverageText(snapshot) };
}

export function deriveDashboardRiskSignals(data: DashboardData): DashboardRiskSignal[] {
  const metrics = new Map(data.metrics.map((metric) => [metric.metricId, metric]));
  return [
    assessThreshold(metrics.get('MET-07'), 'MET-07', 'Utilização do orçamento', 'Aviso a partir de 70% e crítico a partir de 90%.'),
    assessThreshold(metrics.get('MET-09'), 'MET-09', 'Chamadas fora das regras de uso', 'Sinalizar quando a taxa ou o volume for maior que zero.'),
    assessThreshold(metrics.get('MET-10'), 'MET-10', 'Alertas de segurança', 'Sinalizar quando o indicador for maior que zero.'),
  ];
}

function formatDifference(value: number, unit: string) {
  if (unit.includes('PERCENTUAL')) return `${numberFormat.format(Math.abs(value))} ${Math.abs(value) === 1 ? 'ponto percentual' : 'pontos percentuais'}`;
  const formatted = numberFormat.format(Math.abs(value));
  if (unit === 'USD') return `US$ ${formatted}`;
  if (unit === 'USD_POR_CHAMADA') return `${formatted} US$/chamada`;
  if (unit === 'CHAMADAS') return `${formatted} chamadas`;
  if (unit === 'TOKENS_POR_CHAMADA') return `${formatted} tokens/chamada`;
  if (unit === 'EVENTOS_POR_10000_CHAMADAS') return `${formatted} eventos por 10.000 chamadas`;
  return `${formatted} ${unit.toLowerCase().replaceAll('_', ' ')}`;
}

export function deriveMetricTrend(
  metric: DashboardMetric,
  currentFormulaVersion?: string,
  previousFormulaVersion?: string,
): MetricTrend {
  const current = metric.atual;
  const previous = metric.anterior;
  if (!current || !previous || current.status !== 'CONCLUSIVO' || previous.status !== 'CONCLUSIVO'
    || current.valor === null || previous.valor === null || current.unidade !== previous.unidade
    || (currentFormulaVersion !== undefined && previousFormulaVersion !== undefined
      && currentFormulaVersion !== previousFormulaVersion)) {
    return { available: false, direction: 'unknown', text: 'Variação indisponível: um dos períodos não tem dados comparáveis.' };
  }

  const difference = current.valor - previous.valor;
  if (difference === 0) return { available: true, direction: 'same', text: 'Sem variação em relação ao período anterior.' };

  const direction = difference > 0 ? 'increase' : 'decrease';
  const verb = difference > 0 ? 'Aumento' : 'Redução';
  const amount = formatDifference(difference, current.unidade);
  if (current.unidade.includes('PERCENTUAL')) {
    return { available: true, direction, text: `${verb} de ${amount} em relação ao período anterior.` };
  }

  const relative = previous.valor === 0 ? null : Math.abs((difference / previous.valor) * 100);
  const relativeText = relative === null ? ' (base anterior igual a zero; variação percentual não calculada)' : ` (${numberFormat.format(relative)}%)`;
  return { available: true, direction, text: `${verb} de ${amount}${relativeText} em relação ao período anterior.` };
}
