import { useEffect, useMemo, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { PersonalTaskTimePanel } from '../../components/analytics/PersonalTaskTimePanel';
import { getCollaboratorHourlyTokens, type HourlyTokens } from '../../services/collaboratorHourlyTokens';
import { getCollaboratorMonthlyCalls, type CollaboratorMonthlyCalls } from '../../services/collaboratorMonthlyCalls';
import { getCollaboratorToolModelUsage, type CollaboratorToolModelUsage } from '../../services/collaboratorToolModelUsage';
import { useAuthStore } from '../../store/authStore';

type Day = { date: string; tokens: number | null; hours: HourlyTokens[] };
type Box = { x: number; y: number; w: number; h: number };
type Weighted<T> = { item: T; weight: number };
const exact = new Intl.NumberFormat('pt-BR');
const compact = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 });

function monthShift(month: string, offset: number) {
  const [year, part] = month.split('-').map(Number);
  return new Date(Date.UTC(year, part - 1 + offset, 1)).toISOString().slice(0, 7);
}

function daysInPeriod(from: string, to: string, hours: HourlyTokens[]): Day[] {
  const byDate = new Map<string, HourlyTokens[]>();
  hours.forEach((hour) => byDate.set(hour.dia, [...(byDate.get(hour.dia) ?? []), hour]));
  const days: Day[] = [];
  for (let date = new Date(`${from}-01T12:00:00Z`); date < new Date(`${monthShift(to, 1)}-01T12:00:00Z`); date.setUTCDate(date.getUTCDate() + 1)) {
    const key = date.toISOString().slice(0, 10);
    const entries = byDate.get(key) ?? [];
    days.push({ date: key, hours: entries, tokens: entries.some((entry) => entry.tokens === null)
      ? null : entries.reduce((sum, entry) => sum + (entry.tokens ?? 0), 0) });
  }
  return days;
}

function weeklyTotals(days: Day[]) {
  const weeks: Array<{ label: string; end: string; tokens: number | null }> = [];
  for (let index = 0; index < days.length; index += 7) {
    const slice = days.slice(index, index + 7);
    weeks.push({ label: slice[0].date, end: slice[slice.length - 1].date,
      tokens: slice.some((day) => day.tokens === null) ? null : slice.reduce((sum, day) => sum + (day.tokens ?? 0), 0) });
  }
  return weeks;
}

function TokenTrend({ days }: { days: Day[] }) {
  const weeks = weeklyTotals(days);
  const average = weeks.map((_, index) => {
    const window = weeks.slice(Math.max(0, index - 2), index + 1);
    return window.some((week) => week.tokens === null) ? null
      : window.reduce((sum, week) => sum + week.tokens!, 0) / window.length;
  });
  const maximum = Math.max(1, ...weeks.map((week) => week.tokens ?? 0), ...average.map((value) => value ?? 0));
  const ceiling = Math.ceil(maximum * 1.12);
  const left = 75; const right = 950; const top = 26; const bottom = 238;
  const x = (index: number) => left + (index + 0.5) * (right - left) / weeks.length;
  const y = (value: number) => bottom - value / ceiling * (bottom - top);
  const paths: string[] = []; let segment = '';
  average.forEach((value, index) => { if (value === null) { if (segment) paths.push(segment); segment = ''; }
    else segment += `${segment ? ' L' : 'M'} ${x(index)} ${y(value)}`; });
  if (segment) paths.push(segment);
  return <section aria-labelledby="tokens-title" className="mt-8">
    <h2 id="tokens-title" className="font-poppins text-2xl font-semibold text-maestro-navy">01. Tokens ao longo do tempo</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6">
      <div className="flex flex-wrap items-center justify-between gap-3 text-sm text-slate-600"><span>Total de tokens por semana</span><span className="flex items-center gap-4 text-xs"><span><i className="mr-2 inline-block h-2.5 w-2.5 rounded-sm bg-maestro-yellow"/>Tokens</span><span><i className="mr-2 inline-block w-5 border-t-2 border-maestro-teal align-middle"/>Média das últimas 3 semanas</span></span></div>
      <div className="mt-5 overflow-x-auto"><svg className="h-auto min-w-[660px] w-full" viewBox="0 0 1000 285" role="img" aria-label={weeks.map((week) => `${week.label} a ${week.end}: ${week.tokens === null ? 'tokens incompletos' : `${exact.format(week.tokens)} tokens`}`).join('; ')}>
        {[0, 0.5, 1].map((ratio) => <g key={ratio}><line x1={left} x2={right} y1={y(ceiling * ratio)} y2={y(ceiling * ratio)} stroke={ratio === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={ratio === 0 ? undefined : '4 5'}/><text x={left - 10} y={y(ceiling * ratio) + 4} textAnchor="end" fill="#64748b" fontSize="12">{compact.format(Math.round(ceiling * ratio))}</text></g>)}
        {weeks.map((week, index) => <g key={week.label}>{week.tokens === null ? <text x={x(index)} y={bottom - 8} textAnchor="middle" fill="#b45309">—</text> : <rect x={x(index) - Math.min(17, 350 / weeks.length)} y={y(week.tokens)} width={Math.min(34, 700 / weeks.length)} height={bottom - y(week.tokens)} rx="3" fill="#ffbc11"><title>{week.label} a {week.end}: {exact.format(week.tokens)} tokens</title></rect>}{(weeks.length <= 13 || index % 2 === 0) && <text x={x(index)} y="263" textAnchor="middle" fill="#64748b" fontSize="11">{week.label.slice(8, 10)}/{week.label.slice(5, 7)}</text>}</g>)}
        {paths.map((path, index) => <path key={index} d={path} fill="none" stroke="#0a837f" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"/>)}
      </svg></div>
      <p className="mt-2 text-xs text-slate-500">A linha mostra a média das três semanas anteriores, incluindo a semana atual. — indica semana com tokens incompletos.</p>
    </div>
  </section>;
}

function CalendarUsage({ days }: { days: Day[] }) {
  const [chosen, setChosen] = useState('');
  const selected = days.find((day) => day.date === chosen) ?? [...days].reverse().find((day) => day.hours.length > 0) ?? days[days.length - 1];
  const maximum = Math.max(1, ...days.map((day) => day.tokens ?? 0));
  const months = [...new Set(days.map((day) => day.date.slice(0, 7)))];
  const hourly = Array.from({ length: 24 }, (_, hour) => selected?.hours.find((item) => item.hora === hour));
  const maxHour = Math.max(1, ...hourly.map((item) => item?.tokens ?? 0));
  return <section aria-labelledby="calendar-title" className="mt-9"><h2 id="calendar-title" className="font-poppins text-2xl font-semibold text-maestro-navy">02. Calendário de uso</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6"><p className="text-sm text-slate-600">Selecione um dia para ver em quais horários os tokens foram registrados.</p>
      <div className="mt-5 grid gap-5 sm:grid-cols-2 xl:grid-cols-3">{months.map((month) => {
        const monthDays = days.filter((day) => day.date.startsWith(month));
        const offset = (new Date(`${month}-01T12:00:00Z`).getUTCDay() + 6) % 7;
        return <div key={month} className="rounded-xl border border-slate-100 p-3"><h3 className="mb-3 font-semibold capitalize text-maestro-navy">{new Date(`${month}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'long', year: 'numeric', timeZone: 'UTC' })}</h3>
          <div className="grid grid-cols-7 gap-1 text-center text-[10px] text-slate-400">{['S', 'T', 'Q', 'Q', 'S', 'S', 'D'].map((label, index) => <span key={index}>{label}</span>)}{Array.from({ length: offset }, (_, index) => <span key={`blank-${index}`}/>)}{monthDays.map((day) => {
            const intensity = day.tokens === null ? 0 : day.tokens / maximum;
            const background = day.tokens === null ? '#fff1db' : day.tokens === 0 ? '#f1f5f4' : intensity < 0.25 ? '#d3ece5' : intensity < 0.5 ? '#9bd1c4' : intensity < 0.75 ? '#46a799' : '#08645f';
            return <button key={day.date} type="button" onClick={() => setChosen(day.date)} aria-label={`${day.date}: ${day.tokens === null ? 'tokens incompletos' : `${exact.format(day.tokens)} tokens`}`} aria-pressed={selected?.date === day.date} title={`${day.date}: ${day.tokens === null ? 'tokens incompletos' : `${exact.format(day.tokens)} tokens`}`} className={`aspect-square min-w-0 rounded-md text-[11px] font-medium focus-visible:outline focus-visible:outline-2 focus-visible:outline-maestro-teal ${selected?.date === day.date ? 'ring-2 ring-[#ff3d00] ring-offset-1' : ''}`} style={{ backgroundColor: background, color: intensity >= 0.5 ? 'white' : '#002f2e' }}>{day.date.slice(8)}</button>;
          })}</div></div>;
      })}</div>
      <div className="mt-5 flex flex-wrap items-center gap-2 text-xs text-slate-500"><span>Menos tokens</span>{['#f1f5f4', '#d3ece5', '#9bd1c4', '#46a799', '#08645f'].map((color) => <i key={color} className="h-3 w-5 rounded-sm" style={{ backgroundColor: color }}/>) }<span>Mais tokens</span><span className="ml-3">Laranja: dado incompleto</span></div>
      {selected && <div className="mt-6 border-t border-slate-100 pt-5"><h3 className="font-semibold text-maestro-navy">{new Date(`${selected.date}T12:00:00Z`).toLocaleDateString('pt-BR', { dateStyle: 'full', timeZone: 'UTC' })} · {selected.tokens === null ? 'tokens incompletos' : `${exact.format(selected.tokens)} tokens`}</h3>
        <div className="mt-4 flex h-32 min-w-0 items-end gap-1 overflow-x-auto" role="img" aria-label={hourly.map((item, hour) => `${hour}h: ${item?.tokens === null ? 'incompleto' : exact.format(item?.tokens ?? 0)} tokens`).join('; ')}>{hourly.map((item, hour) => <div key={hour} className="flex h-full min-w-[18px] flex-1 flex-col items-center justify-end gap-1" title={`${hour}h: ${item?.tokens === null ? 'tokens incompletos' : `${exact.format(item?.tokens ?? 0)} tokens`}`}><div className="w-full max-w-6 rounded-t bg-maestro-teal" style={{ height: `${item?.tokens === null ? 4 : (item?.tokens ?? 0) / maxHour * 88}%`, backgroundColor: item?.tokens === null ? '#ffbc11' : '#0a837f' }}/><span className="text-[10px] text-slate-500">{hour % 3 === 0 ? `${hour}h` : ''}</span></div>)}</div>
        <p className="mt-2 text-xs text-slate-500">Os horários seguem o registro de uso salvo no sistema.</p>
      </div>}
    </div>
  </section>;
}

function splitBoxes<T>(items: Weighted<T>[], box: Box): Array<{ item: T; box: Box }> {
  if (items.length === 0) return [];
  if (items.length === 1) return [{ item: items[0].item, box }];
  const total = items.reduce((sum, entry) => sum + entry.weight, 0);
  let firstTotal = 0; let split = 0;
  while (split < items.length - 1 && (split === 0 || firstTotal + items[split].weight <= total / 2)) firstTotal += items[split++].weight;
  const fraction = firstTotal / total;
  if (box.w >= box.h) {
    const firstWidth = box.w * fraction;
    return [...splitBoxes(items.slice(0, split), { ...box, w: firstWidth }), ...splitBoxes(items.slice(split), { x: box.x + firstWidth, y: box.y, w: box.w - firstWidth, h: box.h })];
  }
  const firstHeight = box.h * fraction;
  return [...splitBoxes(items.slice(0, split), { ...box, h: firstHeight }), ...splitBoxes(items.slice(split), { x: box.x, y: box.y + firstHeight, w: box.w, h: box.h - firstHeight })];
}

function ToolTreemap({ usage }: { usage: CollaboratorToolModelUsage[] }) {
  const tokenLabel = (model: CollaboratorToolModelUsage) => model.tokens === null
    ? `tokens incompletos (${exact.format(model.chamadasComTokens)} de ${exact.format(model.chamadas)} chamadas com tokens)`
    : `${exact.format(model.tokens)} tokens`;
  const groups = new Map<string, { id: string; name: string; calls: number; models: CollaboratorToolModelUsage[] }>();
  usage.filter((row) => row.chamadas > 0).forEach((row) => { const group = groups.get(row.ferramentaId) ?? { id: row.ferramentaId, name: row.ferramentaNome, calls: 0, models: [] };
    group.calls += row.chamadas; group.models.push(row); groups.set(row.ferramentaId, group); });
  const tools = [...groups.values()].sort((a, b) => b.calls - a.calls);
  const boxes = splitBoxes(tools.map((item) => ({ item, weight: item.calls })), { x: 0, y: 0, w: 1000, h: 430 });
  const colors = ['#0b746e', '#1c8b7c', '#3d9a8b', '#dba52a', '#df712f', '#639c87'];
  return <section aria-labelledby="treemap-title" className="mt-9"><h2 id="treemap-title" className="font-poppins text-2xl font-semibold text-maestro-navy">03. Ferramentas e modelos</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6"><p className="text-sm text-slate-600">A área de cada caixa acompanha a quantidade de chamadas. Dentro delas, veja também os tokens usados por modelo.</p>
      {tools.length === 0 ? <p className="mt-5 text-sm text-slate-500">Nenhuma chamada registrada neste período.</p> : <><div className="mt-5 overflow-x-auto"><svg className="h-auto min-w-[640px] w-full" viewBox="0 0 1000 430" role="img" aria-label={usage.map((row) => `${row.ferramentaNome}, ${row.modeloNome}: ${exact.format(row.chamadas)} chamadas, ${tokenLabel(row)}`).join('; ')}>{boxes.map(({ item: tool, box }, index) => {
          const inset = { x: box.x + 3, y: box.y + 3, w: Math.max(0, box.w - 6), h: Math.max(0, box.h - 6) };
          const modelArea = { x: inset.x + 3, y: inset.y + 28, w: Math.max(0, inset.w - 6), h: Math.max(0, inset.h - 31) };
          const modelBoxes = splitBoxes([...tool.models].sort((a, b) => b.chamadas - a.chamadas).map((item) => ({ item, weight: item.chamadas })), modelArea);
          const fill = colors[index % colors.length];
          return <g key={tool.id}><rect x={inset.x} y={inset.y} width={inset.w} height={inset.h} rx="7" fill="#e9efeb" stroke="#cad7d2"/><title>{tool.name}: {exact.format(tool.calls)} chamadas</title>{inset.w > 90 && inset.h > 35 && <text x={inset.x + 8} y={inset.y + 19} fill="#002f2e" fontSize="13" fontWeight="700">{tool.name.slice(0, Math.floor((inset.w - 12) / 7))}</text>}{modelBoxes.map(({ item: model, box: m }) => <g key={model.modeloId}><rect x={m.x + 2} y={m.y + 2} width={Math.max(0, m.w - 4)} height={Math.max(0, m.h - 4)} rx="5" fill={fill} opacity="0.94"/><title>{tool.name} · {model.modeloNome}: {exact.format(model.chamadas)} chamadas, {tokenLabel(model)}</title>{m.w > 80 && m.h > 30 && <text x={m.x + 9} y={m.y + 20} fill="white" fontSize="12" fontWeight="600">{model.modeloNome.slice(0, Math.floor((m.w - 18) / 7))}</text>}{m.w > 80 && m.h > 54 && <text x={m.x + 9} y={m.y + 39} fill="white" fontSize="11">{exact.format(model.chamadas)} chamadas</text>}{m.w > 105 && m.h > 76 && <text x={m.x + 9} y={m.y + 58} fill="white" fontSize="11">{model.tokens === null ? 'Tokens incompletos' : `${compact.format(model.tokens)} tokens`}</text>}</g>)}</g>;
        })}</svg></div><details className="mt-4 text-sm text-maestro-navy"><summary className="cursor-pointer font-semibold">Ver todos os valores em lista</summary><div className="mt-3 space-y-3">{tools.map((tool) => <div key={tool.id}><strong>{tool.name} · {exact.format(tool.calls)} chamadas</strong><ul className="ml-5 list-disc text-slate-600">{tool.models.map((model) => <li key={model.modeloId}>{model.modeloNome}: {exact.format(model.chamadas)} chamadas · {tokenLabel(model)}</li>)}</ul></div>)}</div></details></>}
    </div>
  </section>;
}

function MonthlyCallsChart({ months }: { months: CollaboratorMonthlyCalls[] }) {
  const maximum = Math.max(1, ...months.map((month) => month.chamadas));
  const ceiling = Math.ceil(maximum * 1.12);
  const left = 70; const right = 950; const top = 24; const bottom = 222;
  const x = (index: number) => left + (index + 0.5) * (right - left) / months.length;
  const y = (value: number) => bottom - value / ceiling * (bottom - top);
  return <section aria-labelledby="calls-title" className="mt-9"><h2 id="calls-title" className="font-poppins text-2xl font-semibold text-maestro-navy">04. Suas chamadas ao longo do tempo</h2><div className="mt-4 rounded-2xl bg-white p-5 sm:p-6"><p className="text-sm text-slate-600">Quantidade de chamadas registradas em cada mês.</p><div className="mt-4 overflow-x-auto"><svg className="h-auto min-w-[560px] w-full" viewBox="0 0 1000 270" role="img" aria-label={months.map((month) => `${month.mes}: ${exact.format(month.chamadas)} chamadas`).join('; ')}>{[0, 0.5, 1].map((ratio) => <g key={ratio}><line x1={left} x2={right} y1={y(ceiling * ratio)} y2={y(ceiling * ratio)} stroke={ratio === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={ratio === 0 ? undefined : '4 5'}/><text x={left - 10} y={y(ceiling * ratio) + 4} textAnchor="end" fill="#64748b" fontSize="12">{exact.format(Math.round(ceiling * ratio))}</text></g>)}{months.map((month, index) => <g key={month.mes}><rect x={x(index) - 27} y={y(month.chamadas)} width="54" height={bottom - y(month.chamadas)} rx="5" fill="#ffbc11"><title>{month.mes}: {exact.format(month.chamadas)} chamadas</title></rect><text x={x(index)} y={Math.max(18, y(month.chamadas) - 8)} textAnchor="middle" fill="#52646b" fontSize="12" fontWeight="600">{exact.format(month.chamadas)}</text><text x={x(index)} y="251" textAnchor="middle" fill="#64748b" fontSize="13">{new Date(`${month.mes}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', year: '2-digit', timeZone: 'UTC' }).replace('.', '')}</text></g>)}</svg></div></div></section>;
}

export function CollaboratorUsageDetails() {
  const user = useAuthStore((state) => state.user);
  const lastDate = new Date(); lastDate.setMonth(lastDate.getMonth() - 1);
  const lastCompleteMonth = `${lastDate.getFullYear()}-${String(lastDate.getMonth() + 1).padStart(2, '0')}`;
  const [referenceMonth, setReferenceMonth] = useState(lastCompleteMonth);
  const [months, setMonths] = useState(2);
  const [hours, setHours] = useState<HourlyTokens[]>([]);
  const [calls, setCalls] = useState<CollaboratorMonthlyCalls[]>([]);
  const [models, setModels] = useState<CollaboratorToolModelUsage[]>([]);
  const [loading, setLoading] = useState(true);
  const [failures, setFailures] = useState<string[]>([]);
  const companyId = user?.company?.id;
  const from = monthShift(referenceMonth, 1 - months);
  useEffect(() => {
    if (!companyId) return;
    const controller = new AbortController();
    setLoading(true); setFailures([]); setHours([]); setCalls([]); setModels([]);
    void Promise.allSettled([
      getCollaboratorHourlyTokens(companyId, from, referenceMonth, controller.signal),
      getCollaboratorToolModelUsage(companyId, from, referenceMonth, controller.signal),
      getCollaboratorMonthlyCalls(companyId, from, referenceMonth, controller.signal),
    ]).then(([hourResult, modelResult, callResult]) => {
      if (controller.signal.aborted) return;
      if (hourResult.status === 'fulfilled') setHours(hourResult.value);
      if (modelResult.status === 'fulfilled') setModels(modelResult.value);
      if (callResult.status === 'fulfilled') setCalls(callResult.value);
      setFailures([hourResult.status === 'rejected' ? 'tokens' : '', modelResult.status === 'rejected' ? 'modelos' : '', callResult.status === 'rejected' ? 'chamadas' : ''].filter(Boolean));
    }).finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [companyId, from, referenceMonth]);
  const days = useMemo(() => daysInPeriod(from, referenceMonth, hours), [from, referenceMonth, hours]);
  if (!user) return null;
  return <AppShell user={user}><main className="mx-auto max-w-[1400px] pb-12">
    <header><p className="text-sm font-semibold text-maestro-teal">Seu espaço pessoal</p><h1 className="mt-1 font-poppins text-3xl font-semibold text-maestro-navy sm:text-4xl">Detalhes de uso</h1><p className="mt-2 text-sm text-slate-600">Explore quando e como você utilizou IA.</p></header>
    <div className="mt-6 flex flex-wrap gap-3 rounded-2xl bg-white p-4"><label className="text-xs text-slate-600">Até o mês<input type="month" aria-label="Mês final dos detalhes de uso" max={lastCompleteMonth} value={referenceMonth} onChange={(event) => { if (event.target.value) setReferenceMonth(event.target.value); }} className="mt-1 block min-h-10 rounded-lg border border-slate-200 px-3 text-sm text-maestro-navy"/></label><label className="text-xs text-slate-600">Período<select aria-label="Período dos detalhes de uso" value={months} onChange={(event) => setMonths(Number(event.target.value))} className="mt-1 block min-h-10 rounded-lg border border-slate-200 px-3 text-sm text-maestro-navy"><option value={2}>2 meses</option><option value={3}>3 meses</option><option value={6}>6 meses</option></select></label></div>
    {loading ? <p role="status" className="mt-6 rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando detalhes de uso…</p> : <>
      {failures.includes('tokens') ? <p role="alert" className="mt-7 rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar tokens e calendário.</p> : <><TokenTrend days={days}/><CalendarUsage days={days}/></>}
      {failures.includes('modelos') ? <p role="alert" className="mt-7 rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar ferramentas e modelos.</p> : <ToolTreemap usage={models}/>}
      {failures.includes('chamadas') ? <p role="alert" className="mt-7 rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar chamadas por mês.</p> : <MonthlyCallsChart months={calls}/>}
    </>}
    {companyId && <PersonalTaskTimePanel companyId={companyId} startMonth={from} endMonth={referenceMonth} />}
  </main></AppShell>;
}
