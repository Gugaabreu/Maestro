import type { TaskOutcomeRow } from '../../services/taskOutcomes';

function totals(rows: TaskOutcomeRow[]) {
  const tasks = rows.reduce((sum, row) => sum + row.tarefas, 0);
  const approved = rows.reduce((sum, row) => sum + row.aprovadas, 0);
  const minutes = rows.reduce((sum, row) => sum + row.minutosTotais, 0);
  const tokens = rows.reduce((sum, row) => sum + (row.tokensPorAprovada ?? 0) * row.aprovadas, 0);
  return {
    tasks,
    approved,
    minutesTotal: minutes,
    minutesPerApproved: approved > 0 ? minutes / approved : null,
    tokensPerApproved: approved > 0 && rows.some(row => row.comIa) ? tokens / approved : null,
  };
}

export function compareTaskOutcomes(rows: TaskOutcomeRow[]) {
  const pairKey = (row: TaskOutcomeRow) => JSON.stringify([
    row.departamentoId, row.colaboradorId, row.tipoTarefa, row.complexidade, row.origem,
  ]);
  const groups = new Map<string, Set<boolean>>();
  for (const row of rows) {
    const key = pairKey(row);
    if (!groups.has(key)) groups.set(key, new Set());
    groups.get(key)!.add(row.comIa);
  }
  const pairedKeys = new Set([...groups].filter(([, variants]) => variants.size === 2).map(([key]) => key));
  const pairedRows = rows.filter(row => pairedKeys.has(pairKey(row)));
  const without = totals(pairedRows.filter(row => !row.comIa));
  const withAi = totals(pairedRows.filter(row => row.comIa));
  const mixedSources = new Set(pairedRows.map(row => row.origem)).size > 1;
  const variationPercent = !mixedSources && without.minutesPerApproved !== null
    && withAi.minutesPerApproved !== null && without.minutesPerApproved > 0
    ? (withAi.minutesPerApproved / without.minutesPerApproved - 1) * 100 : null;
  return {
    pairedRows,
    pairCount: pairedKeys.size,
    excludedTasks: rows.reduce((sum, row) => sum + row.tarefas, 0) - pairedRows.reduce((sum, row) => sum + row.tarefas, 0),
    mixedSources,
    without,
    withAi,
    variationPercent,
  };
}
