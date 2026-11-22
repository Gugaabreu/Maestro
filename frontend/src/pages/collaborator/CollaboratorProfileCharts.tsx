import type { HourlyTokens } from '../../services/collaboratorHourlyTokens';
import type { CollaboratorToolModelUsage } from '../../services/collaboratorToolModelUsage';

/** Soma as chamadas por ferramenta, da mais usada para a menos usada. */
export function summarizeTools(rows: CollaboratorToolModelUsage[]) {
  const tools = new Map<string, { id: string; name: string; calls: number }>();
  for (const row of rows) {
    if (row.chamadas === 0) continue;
    const tool = tools.get(row.ferramentaId);
    if (tool) tool.calls += row.chamadas;
    else tools.set(row.ferramentaId, { id: row.ferramentaId, name: row.ferramentaNome, calls: row.chamadas });
  }
  return [...tools.values()].sort((a, b) => b.calls - a.calls);
}

/** Hora com mais tokens na janela, só quando há uma única hora de pico e nenhum registro sem tokens. */
export function peakTokenHour(hours: HourlyTokens[] | null) {
  if (!hours?.length || hours.some((row) => row.tokens === null || row.registrosSemTokens > 0)) return null;

  const totals = Array<number>(24).fill(0);
  for (const row of hours) totals[row.hora] += row.tokens ?? 0;
  const maximum = Math.max(...totals);
  return maximum > 0 && totals.filter((value) => value === maximum).length === 1
    ? totals.indexOf(maximum) : null;
}
