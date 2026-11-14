import type { DashboardData, DashboardMetric, MetricSnapshot } from './dashboards';

const metricNames: Record<string, string> = {
  'MET-01': 'Chamadas de IA',
  'MET-02': 'Adoção de IA',
  'MET-03': 'Tokens por chamada',
  'MET-04': 'Chamadas bem-sucedidas',
  'MET-05': 'Custo total',
  'MET-06': 'Custo por chamada',
  'MET-07': 'Orçamento consumido',
  'MET-08': 'Custo sem modelo',
  'MET-09': 'Chamadas fora das regras de uso',
  'MET-10': 'Alertas de segurança',
};

export interface DashboardCsvContext {
  view: string;
  scope: string;
  companyId?: string;
  companyName?: string;
  departmentId?: string;
  departmentName?: string;
  toolId?: string;
  toolName?: string;
}

function textCell(value: string) {
  const safe = /^[\s]*[=+@\-\t\r]/.test(value) ? `'${value}` : value;
  return `"${safe.replaceAll('"', '""')}"`;
}

function optionalNumber(value: number | null | undefined) {
  return value === null || value === undefined
    ? ''
    : new Intl.NumberFormat('pt-BR', { useGrouping: false, maximumFractionDigits: 20 }).format(value);
}

function snapshotCells(snapshot: MetricSnapshot | null) {
  return [
    optionalNumber(snapshot?.valor),
    snapshot ? textCell(snapshot.unidade) : '',
    snapshot ? textCell(snapshot.status) : textCell('NÃO RETORNADO'),
    optionalNumber(snapshot?.cobertura.percentual),
    optionalNumber(snapshot?.cobertura.comDadosObrigatorios),
    optionalNumber(snapshot?.cobertura.total),
    snapshot?.cobertura.observacao ? textCell(snapshot.cobertura.observacao) : '',
  ];
}

function metricRow(metric: DashboardMetric) {
  return [
    textCell(metric.metricId),
    textCell(metricNames[metric.metricId] ?? 'Indicador'),
    ...snapshotCells(metric.atual),
    ...snapshotCells(metric.anterior),
  ].join(';');
}

export function buildDashboardCsv(data: DashboardData, context: DashboardCsvContext) {
  const header = [
    'ID do indicador', 'Indicador',
    'Valor atual', 'Unidade atual', 'Estado atual', 'Cobertura atual (%)', 'Registros válidos atuais', 'Registros totais atuais', 'Observação atual',
    'Valor anterior', 'Unidade anterior', 'Estado anterior', 'Cobertura anterior (%)', 'Registros válidos anteriores', 'Registros totais anteriores', 'Observação anterior',
  ].map(textCell).join(';');
  const rows = [header, ...data.metrics.map(metricRow)];
  const metadata = [
    ['Visão', context.view],
    ['Escopo autorizado', context.scope],
    ['Fonte dos dados', 'BFF / API de métricas'],
    ['Empresa', context.companyName ?? 'Não informada'],
    ['ID da empresa', context.companyId ?? 'Não informado'],
    ['Filtro de departamento', context.departmentId
      ? `${context.departmentName ?? 'Departamento selecionado'} (${context.departmentId})`
      : 'Todos os departamentos autorizados'],
    ['Filtro de ferramenta', context.toolId
      ? `${context.toolName ?? 'Ferramenta selecionada'} (${context.toolId})`
      : 'Todas as ferramentas autorizadas'],
    ['Periodicidade', data.period],
    ['Período atual', data.currentPeriod.label],
    ['Período anterior', data.previousPeriod.label],
    ['Fórmula atual', data.formulaVersion],
    ['Fórmula anterior', data.previousFormulaVersion],
  ].map(([label, value]) => `${textCell(label)};${textCell(value)}`);
  return `\uFEFF${[...metadata, '', ...rows].join('\r\n')}`;
}

function inclusiveEndToken(exclusiveEnd: string) {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(exclusiveEnd);
  if (!match) return 'atual';
  const date = new Date(Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])));
  date.setUTCDate(date.getUTCDate() - 1);
  return `${date.getUTCFullYear()}${String(date.getUTCMonth() + 1).padStart(2, '0')}${String(date.getUTCDate()).padStart(2, '0')}`;
}

export function downloadDashboardCsv(data: DashboardData, context: DashboardCsvContext) {
  const csv = buildDashboardCsv(data, context);
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  const start = data.currentPeriod.from.replace(/[^\d]/g, '').slice(0, 8) || 'periodo';
  const end = inclusiveEndToken(data.currentPeriod.to);

  link.href = url;
  link.download = `maestro-indicadores-${data.period.toLowerCase()}-${start}-${end}.csv`;
  link.style.display = 'none';
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 0);
}
