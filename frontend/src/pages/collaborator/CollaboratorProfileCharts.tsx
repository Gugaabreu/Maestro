import type { AiUsageInference } from '../../services/aiProfiles';
import type { HourlyTokens } from '../../services/collaboratorHourlyTokens';
import type { CollaboratorMonthlyCalls } from '../../services/collaboratorMonthlyCalls';
import type { CollaboratorToolModelUsage } from '../../services/collaboratorToolModelUsage';
import { daysInPeriod, weeklyTotals } from './usagePeriods';

const numbers = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const shortDate = new Intl.DateTimeFormat('pt-BR', { day: '2-digit', month: '2-digit', timeZone: 'UTC' });
const shortMonth = new Intl.DateTimeFormat('pt-BR', { month: 'short', timeZone: 'UTC' });
const percent = new Intl.NumberFormat('pt-BR', { style: 'percent', maximumFractionDigits: 1 });
const seriesColors = ['bg-[#9af3df]', 'bg-maestro-yellow', 'bg-[#80aaae]', 'bg-[#b9c5ac]'];
const panel = 'min-w-0 rounded-2xl border border-white/10 bg-[#113e3e] p-5 sm:p-6';

// Medianas observadas no artefato profile_descriptions.json da SUI-376.
const referenceMedians = [
  { label: 'Mediana P01', tokens: 1356.56, tools: 3, color: seriesColors[0] },
  { label: 'Mediana P02', tokens: 432.63, tools: 6, color: seriesColors[2] },
];

export function ProfileClusterChart({ profile }: { profile: AiUsageInference | null }) {
  if (profile?.tokens_per_request_3m == null || profile.distinct_tools_3m == null) return null;

  const personal = {
    label: 'Seu perfil', tokens: profile.tokens_per_request_3m, tools: profile.distinct_tools_3m, color: seriesColors[1],
  };
  const points = profile.model_version === 'sui376-kmeans-1.0.0' ? [...referenceMedians, personal] : [personal];
  const maxTools = Math.max(2, Math.ceil(Math.max(...points.map((point) => point.tools)) / 2) * 2 + 2);
  const maxTokens = Math.ceil(Math.max(100, ...points.map((point) => point.tokens)) / 200) * 200 + 200;
  const summary = points.map((point) => `${point.label}: ${numbers.format(point.tokens)} tokens por chamada e ${numbers.format(point.tools)} ferramentas`).join('; ');

  return <section className={panel} aria-labelledby="profile-cluster-heading">
    <h2 id="profile-cluster-heading" className="font-poppins text-lg font-semibold">Posicionamento no cluster</h2>
    <p className="mt-1 text-sm text-[#b1cbc8]">{points.length > 1 ? 'Seu perfil e as medianas da referência sintética em dois eixos.' : 'Seu perfil em dois eixos.'}</p>
    <figure className="mt-5" role="img" aria-label={summary}>
      <p className="mb-1 text-xs text-[#b1cbc8]">Tokens por chamada</p>
      <div className="grid grid-cols-[auto_minmax(0,1fr)] gap-x-2">
        <div className="flex h-32 flex-col justify-between text-right text-xs tabular-nums text-[#b1cbc8]" aria-hidden="true">
          <span>{numbers.format(maxTokens)}</span><span>{numbers.format(maxTokens / 2)}</span><span>0</span>
        </div>
        <div className="relative h-32 border-b border-l border-white/35 bg-[#0c3333]" aria-hidden="true">
          <div className="absolute inset-x-0 top-1/2 border-t border-white/15" />
          {points.map((point) => <span key={point.label}
            className={`absolute h-2.5 w-2.5 -translate-x-1/2 translate-y-1/2 rounded-full ring-2 ring-[#0c3333] ${point.color}`}
            style={{ left: `${point.tools / maxTools * 100}%`, bottom: `${point.tokens / maxTokens * 100}%` }}
            title={`${point.label} · ${numbers.format(point.tokens)} tokens/chamada · ${point.tools} ferramentas`}
          />)}
        </div>
        <div className="col-start-2 mt-1 flex justify-between text-xs tabular-nums text-[#b1cbc8]" aria-hidden="true">
          <span>0</span><span>{numbers.format(maxTools / 2)}</span><span>{numbers.format(maxTools)}</span>
        </div>
        <p className="col-start-2 mt-1 text-center text-xs text-[#b1cbc8]">Ferramentas distintas</p>
      </div>
    </figure>
    <ul className="mt-4 flex flex-wrap gap-x-4 gap-y-2 text-xs text-[#d3e8e5]">
      {[personal, ...points.filter((point) => point !== personal)].map((point) => <li className="flex items-center gap-1.5" key={point.label}>
        <span className={`h-2 w-2 rounded-full ${point.color}`} aria-hidden="true" />{point.label}
      </li>)}
    </ul>
  </section>;
}

export function ProfileRhythm({ from, to, hours, calls }: {
  from: string; to: string; hours: HourlyTokens[] | null; calls: CollaboratorMonthlyCalls[] | null;
}) {
  let weeks: ReturnType<typeof weeklyTotals> = [];
  if (hours?.length) {
    const days = daysInPeriod(from, to, hours);
    const firstMonday = days.findIndex((day) => new Date(`${day.date}T12:00:00Z`).getUTCDay() === 1);
    const fullDays = days.length - firstMonday;
    weeks = weeklyTotals(days.slice(firstMonday, firstMonday + fullDays - fullDays % 7)).slice(-4);
  }
  const maximum = Math.max(1, ...weeks.map((week) => week.tokens ?? 0));

  return <section className={panel} aria-labelledby="profile-weekly-heading">
    <h2 id="profile-weekly-heading" className="font-poppins text-lg font-semibold">Ritmo semanal</h2>
    <p className="mt-1 text-sm text-[#b1cbc8]">Tokens nas últimas quatro semanas completas da janela.</p>
    {weeks.length ? <ul className="mt-5 space-y-3">
      {weeks.map((week) => <li key={week.label} className="grid grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-2 text-xs tabular-nums sm:gap-3">
        <span className="text-[#b1cbc8]">{shortDate.format(new Date(week.label))}–{shortDate.format(new Date(week.end))}</span>
        <span aria-hidden="true" className="h-2 overflow-hidden rounded-full bg-white/10">
          {week.tokens !== null && <span className="block h-full rounded-full bg-[#9af3df]" style={{ width: `${week.tokens / maximum * 100}%` }} />}
        </span>
        <strong className="text-right font-semibold">{week.tokens === null ? 'Incompleto' : numbers.format(week.tokens)}</strong>
      </li>)}
    </ul> : <p className="mt-5 text-sm text-[#b1cbc8]">{hours ? 'Nenhum registro de tokens nesta janela.' : 'Dados semanais indisponíveis.'}</p>}
    {calls && calls.length > 0 && <div className="mt-5 border-t border-white/10 pt-3">
      <h3 className="text-xs font-semibold text-[#d3e8e5]">Chamadas por mês</h3>
      <dl className="mt-2 flex flex-wrap gap-x-6 gap-y-1 text-sm tabular-nums">
        {calls.map((row) => <div key={row.mes} className="flex items-baseline gap-2">
          <dt className="text-xs text-[#b1cbc8]">{shortMonth.format(new Date(`${row.mes}-01`))}</dt>
          <dd>{numbers.format(row.chamadas)}</dd>
        </div>)}
      </dl>
    </div>}
  </section>;
}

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

export function ToolShare({ tools }: { tools: ReturnType<typeof summarizeTools> }) {
  const total = tools.reduce((sum, tool) => sum + tool.calls, 0);
  if (!total) return null;
  const mainTools = tools.slice(0, 3);
  const otherCalls = total - mainTools.reduce((sum, tool) => sum + tool.calls, 0);
  const segments = otherCalls ? [...mainTools, { id: '', name: 'Outras', calls: otherCalls }] : mainTools;

  return <div className="mt-3">
    <div aria-hidden="true" className="flex h-1.5 overflow-hidden rounded-full">
      {segments.map((tool, index) => <span key={tool.id} className={seriesColors[index]} style={{ width: `${tool.calls / total * 100}%` }} />)}
    </div>
    <ul className="mt-2 flex flex-wrap gap-x-3 gap-y-1 text-xs text-[#d3e8e5]" aria-label="Participação nas chamadas por ferramenta">
      {segments.map((tool, index) => <li key={tool.id} className="flex items-center gap-1.5">
        <span className={`h-1.5 w-1.5 rounded-full ${seriesColors[index]}`} aria-hidden="true" />
        <span>{tool.name} {percent.format(tool.calls / total)}</span>
      </li>)}
    </ul>
  </div>;
}

export function peakTokenHour(hours: HourlyTokens[] | null) {
  if (!hours?.length || hours.some((row) => row.tokens === null || row.registrosSemTokens > 0)) return null;

  const totals = Array<number>(24).fill(0);
  for (const row of hours) totals[row.hora] += row.tokens ?? 0;
  const maximum = Math.max(...totals);
  return maximum > 0 && totals.filter((value) => value === maximum).length === 1
    ? totals.indexOf(maximum) : null;
}
