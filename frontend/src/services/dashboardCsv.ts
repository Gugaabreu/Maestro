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
  'MET-09': 'Uso fora da política',
  'MET-10': 'Eventos de segurança',
};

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

export function buildDashboardCsv(data: DashboardData) {
  const header = [
    'ID do indicador', 'Indicador',
    'Valor atual', 'Unidade atual', 'Estado atual', 'Cobertura atual (%)', 'Registros válidos atuais', 'Registros totais atuais',
    'Valor anterior', 'Unidade anterior', 'Estado anterior', 'Cobertura anterior (%)', 'Registros válidos anteriores', 'Registros totais anteriores',
  ].map(textCell).join(';');
  const rows = [header, ...data.metrics.map(metricRow)];
  const metadata = [
    ['Período atual', data.currentPeriod.label],
    ['Período anterior', data.previousPeriod.label],
    ['Fórmula atual', data.formulaVersion],
    ['Fórmula anterior', data.previousFormulaVersion],
  ].map(([label, value]) => `${textCell(label)};${textCell(value)}`);
  return `\uFEFF${[...metadata, '', ...rows].join('\r\n')}`;
}

export function downloadDashboardCsv(data: DashboardData) {
  const csv = buildDashboardCsv(data);
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  const start = data.currentPeriod.from.replace(/[^\d]/g, '').slice(0, 8) || 'periodo';
  const end = data.currentPeriod.to.replace(/[^\d]/g, '').slice(0, 8) || 'atual';

  link.href = url;
  link.download = `maestro-indicadores-${data.period.toLowerCase()}-${start}-${end}.csv`;
  link.style.display = 'none';
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 0);
}
