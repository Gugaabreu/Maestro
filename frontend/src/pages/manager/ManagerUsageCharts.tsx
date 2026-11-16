import { useState } from 'react';
import type { ManagerUsageDetails } from '../../services/managerUsageDetails';

const exact = new Intl.NumberFormat('pt-BR');
const compact = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 });
export type ManagerUsageDay = { date: string; total: number | null; hours: ManagerUsageDetails['porHora'] };
type Box = { x: number; y: number; w: number; h: number };
type Weighted<T> = { item: T; weight: number };

function splitBoxes<T>(items: Weighted<T>[], box: Box): Array<{ item: T; box: Box }> {
  if (items.length === 0) return [];
  if (items.length === 1) return [{ item: items[0].item, box }];
  const total = items.reduce((sum, entry) => sum + entry.weight, 0);
  let firstTotal = 0;
  let split = 0;
  while (split < items.length - 1 && (split === 0 || firstTotal + items[split].weight <= total / 2)) {
    firstTotal += items[split++].weight;
  }
  const fraction = firstTotal / total;
  if (box.w >= box.h) {
    const firstWidth = box.w * fraction;
    return [
      ...splitBoxes(items.slice(0, split), { ...box, w: firstWidth }),
      ...splitBoxes(items.slice(split), { x: box.x + firstWidth, y: box.y, w: box.w - firstWidth, h: box.h }),
    ];
  }
  const firstHeight = box.h * fraction;
  return [
    ...splitBoxes(items.slice(0, split), { ...box, h: firstHeight }),
    ...splitBoxes(items.slice(split), { x: box.x, y: box.y + firstHeight, w: box.w, h: box.h - firstHeight }),
  ];
}

export function ManagerToolTreemap({ usage }: { usage: ManagerUsageDetails['modelos'] }) {
  const groups = new Map<string, { id: string; name: string; calls: number; models: ManagerUsageDetails['modelos'] }>();
  usage.filter((row) => row.chamadas > 0).forEach((row) => {
    const group = groups.get(row.ferramentaId) ?? { id: row.ferramentaId, name: row.ferramentaNome, calls: 0, models: [] };
    group.calls += row.chamadas;
    group.models.push(row);
    groups.set(row.ferramentaId, group);
  });
  const tools = [...groups.values()].sort((a, b) => b.calls - a.calls);
  const boxes = splitBoxes(tools.map((item) => ({ item, weight: item.calls })), { x: 0, y: 0, w: 1000, h: 430 });
  const colors = ['#0b746e', '#1c8b7c', '#3d9a8b', '#dba52a', '#df712f', '#639c87'];

  return <section aria-labelledby="manager-treemap-title" className="mt-9">
    <h2 id="manager-treemap-title" className="font-poppins text-2xl font-semibold text-maestro-navy">03. Ferramentas e modelos</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6">
      <p className="text-sm text-slate-600">A área de cada caixa acompanha as chamadas. As caixas internas mostram os modelos de cada ferramenta.</p>
      {tools.length === 0 ? <p className="mt-5 text-sm text-slate-500">Nenhuma chamada registrada neste período.</p> : <>
        <div className="mt-5 overflow-x-auto"><svg className="h-auto min-w-[640px] w-full" viewBox="0 0 1000 430" role="img" aria-label={usage.map((row) => `${row.ferramentaNome}, ${row.modeloNome}: ${exact.format(row.chamadas)} chamadas`).join('; ')}>
          {boxes.map(({ item: tool, box }, index) => {
            const inset = { x: box.x + 3, y: box.y + 3, w: Math.max(0, box.w - 6), h: Math.max(0, box.h - 6) };
            const modelArea = { x: inset.x + 3, y: inset.y + 28, w: Math.max(0, inset.w - 6), h: Math.max(0, inset.h - 31) };
            const modelBoxes = splitBoxes([...tool.models].sort((a, b) => b.chamadas - a.chamadas).map((item) => ({ item, weight: item.chamadas })), modelArea);
            const fill = colors[index % colors.length];
            return <g key={tool.id}>
              <rect x={inset.x} y={inset.y} width={inset.w} height={inset.h} rx="7" fill="#e9efeb" stroke="#cad7d2"/>
              <title>{tool.name}: {exact.format(tool.calls)} chamadas</title>
              {inset.w > 90 && inset.h > 35 && <text x={inset.x + 8} y={inset.y + 19} fill="#002f2e" fontSize="13" fontWeight="700">{tool.name.slice(0, Math.floor((inset.w - 12) / 7))}</text>}
              {modelBoxes.map(({ item: model, box: modelBox }) => <g key={model.modeloId}>
                <rect x={modelBox.x + 2} y={modelBox.y + 2} width={Math.max(0, modelBox.w - 4)} height={Math.max(0, modelBox.h - 4)} rx="5" fill={fill} opacity="0.94"/>
                <title>{tool.name} · {model.modeloNome}: {exact.format(model.chamadas)} chamadas</title>
                {modelBox.w > 80 && modelBox.h > 30 && <text x={modelBox.x + 9} y={modelBox.y + 20} fill="white" fontSize="12" fontWeight="600">{model.modeloNome.slice(0, Math.floor((modelBox.w - 18) / 7))}</text>}
                {modelBox.w > 80 && modelBox.h > 54 && <text x={modelBox.x + 9} y={modelBox.y + 39} fill="white" fontSize="11">{exact.format(model.chamadas)} chamadas</text>}
              </g>)}
            </g>;
          })}
        </svg></div>
        <details className="mt-4 text-sm text-maestro-navy"><summary className="cursor-pointer font-semibold">Ver todos os valores em lista</summary><div className="mt-3 space-y-3">{tools.map((tool) => <div key={tool.id}><strong>{tool.name} · {exact.format(tool.calls)} chamadas</strong><ul className="ml-5 list-disc text-slate-600">{tool.models.map((model) => <li key={model.modeloId}>{model.modeloNome}: {exact.format(model.chamadas)}</li>)}</ul></div>)}</div></details>
      </>}
    </div>
  </section>;
}

export function ManagerTokensTrend({ days }: { days: ManagerUsageDay[] }) {
  const weeks: Array<{ start: string; end: string; value: number | null }> = [];
  for (let index = 0; index < days.length; index += 7) {
    const part = days.slice(index, index + 7);
    weeks.push({ start: part[0].date, end: part[part.length - 1].date,
      value: part.some((day) => day.total === null) ? null : part.reduce((sum, day) => sum + (day.total ?? 0), 0) });
  }
  const average = weeks.map((_, index) => {
    const window = weeks.slice(Math.max(0, index - 2), index + 1);
    return window.some((week) => week.value === null) ? null
      : window.reduce((sum, week) => sum + (week.value ?? 0), 0) / window.length;
  });
  const ceiling = Math.ceil(Math.max(1, ...weeks.map((week) => week.value ?? 0), ...average.map((value) => value ?? 0)) * 1.12);
  const left = 75; const right = 950; const top = 26; const bottom = 238;
  const x = (index: number) => left + (index + 0.5) * (right - left) / Math.max(1, weeks.length);
  const y = (value: number) => bottom - value / ceiling * (bottom - top);
  const paths: string[] = []; let segment = '';
  average.forEach((value, index) => {
    if (value === null) { if (segment) paths.push(segment); segment = ''; }
    else segment = segment ? `${segment} L ${x(index)} ${y(value)}` : `M ${x(index)} ${y(value)}`;
  });
  if (segment) paths.push(segment);
  return <section className="mt-8"><h2 className="font-poppins text-2xl font-semibold text-maestro-navy">01. Tokens ao longo do tempo</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6"><div className="flex flex-wrap justify-between gap-3 text-sm text-slate-600"><span>Total de tokens por semana</span><span className="flex gap-4 text-xs"><span><i className="mr-2 inline-block h-2.5 w-2.5 rounded-sm bg-maestro-yellow"/>Tokens</span><span><i className="mr-2 inline-block w-5 border-t-2 border-maestro-teal align-middle"/>Média das últimas 3 semanas</span></span></div>
      <div className="mt-5 overflow-x-auto"><svg className="h-auto min-w-[660px] w-full" viewBox="0 0 1000 285" role="img" aria-label={weeks.map((week) => `${week.start} a ${week.end}: ${week.value === null ? 'tokens incompletos' : `${exact.format(week.value)} tokens`}`).join('; ')}>
        {[0, 0.5, 1].map((ratio) => <g key={ratio}><line x1={left} x2={right} y1={y(ceiling * ratio)} y2={y(ceiling * ratio)} stroke={ratio === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={ratio === 0 ? undefined : '4 5'}/><text x={left - 10} y={y(ceiling * ratio) + 4} textAnchor="end" fill="#64748b" fontSize="12">{compact.format(Math.round(ceiling * ratio))}</text></g>)}
        {weeks.map((week, index) => <g key={week.start}>{week.value === null ? <text x={x(index)} y={bottom - 8} textAnchor="middle" fill="#b45309">—</text> : <rect x={x(index) - Math.min(17, 350 / weeks.length)} y={y(week.value)} width={Math.min(34, 700 / weeks.length)} height={bottom - y(week.value)} rx="3" fill="#ffbc11"><title>{week.start} a {week.end}: {exact.format(week.value)} tokens</title></rect>}{(weeks.length <= 13 || index % 2 === 0) && <text x={x(index)} y="263" textAnchor="middle" fill="#64748b" fontSize="11">{week.start.slice(8, 10)}/{week.start.slice(5, 7)}</text>}</g>)}
        {paths.map((path, index) => <path key={index} d={path} fill="none" stroke="#0a837f" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"/>)}
      </svg></div><p className="mt-2 text-xs text-slate-500">A linha mostra a média móvel de até três semanas, incluindo a semana atual.</p>
    </div></section>;
}

export function ManagerUsageCalendar({ days }: { days: ManagerUsageDay[] }) {
  const [chosen, setChosen] = useState('');
  const selected = days.find((day) => day.date === chosen) ?? [...days].reverse().find((day) => day.hours.length > 0) ?? days[days.length - 1];
  const maximum = Math.max(1, ...days.map((day) => day.total ?? 0));
  const months = [...new Set(days.map((day) => day.date.slice(0, 7)))];
  const hourly = Array.from({ length: 24 }, (_, hour) => selected?.hours.find((item) => item.hora === hour));
  const maxHour = Math.max(1, ...hourly.map((item) => item?.tokens ?? 0));

  return <section aria-labelledby="manager-calendar-title" className="mt-9">
    <h2 id="manager-calendar-title" className="font-poppins text-2xl font-semibold text-maestro-navy">02. Calendário de uso</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6">
      <p className="text-sm text-slate-600">Selecione um dia para ver em quais horários os tokens foram registrados.</p>
      <div className="mt-5 grid gap-5 sm:grid-cols-2 xl:grid-cols-3">{months.map((month) => {
        const monthDays = days.filter((day) => day.date.startsWith(month));
        const offset = (new Date(`${month}-01T12:00:00Z`).getUTCDay() + 6) % 7;
        return <div key={month} className="rounded-xl border border-slate-100 p-3">
          <h3 className="mb-3 font-semibold capitalize text-maestro-navy">{new Date(`${month}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'long', year: 'numeric', timeZone: 'UTC' })}</h3>
          <div className="grid grid-cols-7 gap-1 text-center text-[10px] text-slate-400">
            {['S', 'T', 'Q', 'Q', 'S', 'S', 'D'].map((label, index) => <span key={index}>{label}</span>)}
            {Array.from({ length: offset }, (_, index) => <span key={`blank-${index}`}/>)}
            {monthDays.map((day) => {
              const intensity = day.total === null ? 0 : day.total / maximum;
              const background = day.total === null ? '#fff1db' : day.total === 0 ? '#f1f5f4' : intensity < 0.25 ? '#d3ece5' : intensity < 0.5 ? '#9bd1c4' : intensity < 0.75 ? '#46a799' : '#08645f';
              return <button key={day.date} type="button" onClick={() => setChosen(day.date)} aria-label={`${day.date}: ${day.total === null ? 'tokens incompletos' : `${exact.format(day.total)} tokens`}`} aria-pressed={selected?.date === day.date} title={`${day.date}: ${day.total === null ? 'tokens incompletos' : `${exact.format(day.total)} tokens`}`} className={`aspect-square min-w-0 rounded-md text-[11px] font-medium focus-visible:outline focus-visible:outline-2 focus-visible:outline-maestro-teal ${selected?.date === day.date ? 'ring-2 ring-[#ff3d00] ring-offset-1' : ''}`} style={{ backgroundColor: background, color: intensity >= 0.5 ? 'white' : '#002f2e' }}>{day.date.slice(8)}</button>;
            })}
          </div>
        </div>;
      })}</div>
      <div className="mt-5 flex flex-wrap items-center gap-2 text-xs text-slate-500"><span>Menos tokens</span>{['#f1f5f4', '#d3ece5', '#9bd1c4', '#46a799', '#08645f'].map((color) => <i key={color} className="h-3 w-5 rounded-sm" style={{ backgroundColor: color }}/>) }<span>Mais tokens</span><span className="ml-3">Laranja: dado incompleto</span></div>
      {selected && <div className="mt-6 border-t border-slate-100 pt-5">
        <h3 className="font-semibold text-maestro-navy">{new Date(`${selected.date}T12:00:00Z`).toLocaleDateString('pt-BR', { dateStyle: 'full', timeZone: 'UTC' })} · {selected.total === null ? 'tokens incompletos' : `${exact.format(selected.total)} tokens`}</h3>
        <div className="mt-4 flex h-32 min-w-0 items-end gap-1 overflow-x-auto" role="img" aria-label={hourly.map((item, hour) => `${hour}h: ${item?.tokens === null ? 'incompleto' : `${exact.format(item?.tokens ?? 0)} tokens`}`).join('; ')}>
          {hourly.map((item, hour) => <div key={hour} className="flex h-full min-w-[18px] flex-1 flex-col items-center justify-end gap-1" title={`${hour}h: ${item?.tokens === null ? 'tokens incompletos' : `${exact.format(item?.tokens ?? 0)} tokens`}`}>
            <div className="w-full max-w-6 rounded-t" style={{ height: `${item?.tokens === null ? 4 : Math.max(2, (item?.tokens ?? 0) / maxHour * 88)}%`, backgroundColor: item?.tokens === null ? '#ffbc11' : '#0a837f' }}/>
            <span className="text-[10px] text-slate-500">{hour % 3 === 0 ? `${hour}h` : ''}</span>
          </div>)}
        </div>
        <p className="mt-2 text-xs text-slate-500">Os horários seguem os registros de uso salvos no sistema.</p>
      </div>}
    </div>
  </section>;
}

export function ManagerMonthlyCalls({ months, audience = 'equipe' }: {
  months: Array<{ mes: string; chamadas: number }>;
  audience?: 'equipe' | 'pessoais';
}) {
  const maximum = Math.max(1, ...months.map((month) => month.chamadas));
  const ceiling = Math.ceil(maximum * 1.12);
  const left = 70; const right = 950; const top = 24; const bottom = 222;
  const x = (index: number) => left + (index + 0.5) * (right - left) / Math.max(1, months.length);
  const y = (value: number) => bottom - value / ceiling * (bottom - top);
  return <section aria-labelledby="manager-calls-title" className="mt-9">
    <h2 id="manager-calls-title" className="font-poppins text-2xl font-semibold text-maestro-navy">04. {audience === 'pessoais' ? 'Suas chamadas ao longo do tempo' : 'Chamadas da equipe ao longo do tempo'}</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6">
      <p className="text-sm text-slate-600">Quantidade de chamadas registradas em cada mês.</p>
      <div className="mt-4 overflow-x-auto"><svg className="h-auto min-w-[560px] w-full" viewBox="0 0 1000 270" role="img" aria-label={months.map((month) => `${month.mes}: ${exact.format(month.chamadas)} chamadas`).join('; ')}>
        {[0, 0.5, 1].map((ratio) => <g key={ratio}><line x1={left} x2={right} y1={y(ceiling * ratio)} y2={y(ceiling * ratio)} stroke={ratio === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={ratio === 0 ? undefined : '4 5'}/><text x={left - 10} y={y(ceiling * ratio) + 4} textAnchor="end" fill="#64748b" fontSize="12">{exact.format(Math.round(ceiling * ratio))}</text></g>)}
        {months.map((month, index) => <g key={month.mes}><rect x={x(index) - 27} y={y(month.chamadas)} width="54" height={bottom - y(month.chamadas)} rx="5" fill="#ffbc11"><title>{month.mes}: {exact.format(month.chamadas)} chamadas</title></rect><text x={x(index)} y={Math.max(18, y(month.chamadas) - 8)} textAnchor="middle" fill="#52646b" fontSize="12" fontWeight="600">{exact.format(month.chamadas)}</text><text x={x(index)} y="251" textAnchor="middle" fill="#64748b" fontSize="13">{new Date(`${month.mes}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', year: '2-digit', timeZone: 'UTC' }).replace('.', '')}</text></g>)}
      </svg></div>
    </div>
  </section>;
}

export function PolicyTokensColumns({ months }: { months: ManagerUsageDetails['foraPolitica'] }) {
  const format = compact;
  const maximum = Math.max(1, ...months.map((month) => month.tokensForaPolitica ?? 0));
  const ceiling = Math.ceil(maximum * 1.1 / 5) * 5;
  const left = 82; const right = 970; const top = 25; const bottom = 235;
  const x = (index: number) => left + (index + 0.5) * (right - left) / months.length;
  const y = (value: number) => bottom - value / ceiling * (bottom - top);

  return <section aria-labelledby="policy-tokens-manager-title" className="mt-9">
    <h2 id="policy-tokens-manager-title" className="font-poppins text-2xl font-semibold text-maestro-navy">05. Tokens em chamadas fora das regras de uso</h2>
    <div className="mt-4 rounded-2xl bg-white p-5 sm:p-6">
      <p className="text-sm text-slate-600">Volume de tokens em chamadas da equipe classificadas fora das regras de uso, mês a mês.</p>
      <div className="mt-5 overflow-x-auto"><svg className="h-auto min-w-[640px] w-full" viewBox="0 0 1000 280" role="img" aria-label={months.map((month) => `${month.mes}: ${month.tokensForaPolitica === null ? 'inconclusivo' : `${exact.format(month.tokensForaPolitica)} tokens`}`).join('; ')}>
        <text x="0" y="14" fill="#64748b" fontSize="12">Tokens</text>
        {[0, 1, 2, 3, 4].map((tick) => {
          const value = ceiling * tick / 4;
          return <g key={tick}><line x1={left} x2={right} y1={y(value)} y2={y(value)} stroke={tick === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={tick === 0 ? undefined : '4 5'}/><text x={left - 12} y={y(value) + 4} textAnchor="end" fill="#64748b" fontSize="12">{format.format(value)}</text></g>;
        })}
        <line x1={left} x2={left} y1={top} y2={bottom} stroke="#94a3b8"/>
        {months.map((month, index) => <g key={month.mes}>
          {month.tokensForaPolitica === null ? <text x={x(index)} y={bottom - 12} textAnchor="middle" fill="#94a3b8" fontSize="16">—</text> : <>
            <rect x={x(index) - 26} y={y(month.tokensForaPolitica)} width="52" height={bottom - y(month.tokensForaPolitica)} rx="5" fill="#ff3d00"><title>{month.mes}: {exact.format(month.tokensForaPolitica)} tokens em chamadas fora das regras de uso · {exact.format(month.chamadasForaPolitica)} de {exact.format(month.chamadas)} chamadas</title></rect>
            <text x={x(index)} y={Math.max(18, y(month.tokensForaPolitica) - 9)} textAnchor="middle" fill="#002f2e" fontSize="12" fontWeight="600">{format.format(month.tokensForaPolitica)}</text>
          </>}
          <text x={x(index)} y="263" textAnchor="middle" fill="#64748b" fontSize="13">{new Date(`${month.mes}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', year: '2-digit', timeZone: 'UTC' }).replace('.', '')}</text>
        </g>)}
      </svg></div>
      {months.some((month) => !month.classificacaoCompleta && month.chamadas > 0) && <p className="mt-2 text-xs text-[#a6421d]">A classificação das regras de uso tem cobertura parcial em pelo menos um mês; usos sem aprovação são tratados como fora das regras.</p>}
      <p className="mt-2 text-xs text-slate-500">— indica ausência de chamadas ou tokens incompletos. Passe o cursor sobre a coluna para ver também a quantidade de chamadas.</p>
    </div>
  </section>;
}
