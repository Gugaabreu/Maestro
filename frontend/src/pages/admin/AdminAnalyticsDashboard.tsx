import { useEffect, useRef, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { dashboardFailure } from '../../hooks/useDashboardQuery';
import {
  getAdminDashboard, getAdminDashboardFilterOptions, type DashboardData,
  type DashboardFilterOption, type MetricSnapshot,
} from '../../services/dashboards';
import { listDepartments, type DepartmentRecord } from '../../services/departments';
import { useAuthStore } from '../../store/authStore';
import { getBudgetSeries, type BudgetMonth } from '../../services/budgetSeries';
import { getPolicyTokenSeries, type PolicyTokenMonth } from '../../services/policyTokenSeries';
import { getDepartmentAdoption, type DepartmentAdoption } from '../../services/adoptionDepartments';
import { getAdoptionHistory, type AdoptionHistory } from '../../services/adoptionHistory';
import { adoptionBubbleLayout } from './adoptionBubbleLayout';
import { getModelUsageCost, type ModelUsageCost } from '../../services/modelUsageCost';
import { getEstimatedSpendEmployees, type EstimatedSpendEmployee } from '../../services/estimatedSpendEmployees';

type MonthPoint = { month: string; calls: MetricSnapshot | null; tokens: MetricSnapshot | null };

function shiftMonth(month: string, offset: number) {
  const [year, number] = month.split('-').map(Number);
  return new Date(Date.UTC(year, number - 1 + offset, 1)).toISOString().slice(0, 7);
}

function metric(data: DashboardData, id: string, previous: boolean) {
  const item = data.metrics.find((entry) => entry.metricId === id);
  return (previous ? item?.anterior : item?.atual) ?? null;
}

export async function loadSeries(referenceMonth: string, months: number, departmentId: string, toolId: string, signal: AbortSignal) {
  const requests = Array.from({ length: Math.ceil(months / 2) }, (_, index) =>
    getAdminDashboard({ period: 'MONTHLY', referenceMonth: shiftMonth(referenceMonth, -index * 2),
      ...(departmentId ? { departmentId } : {}), ...(toolId ? { toolId } : {}) }, signal));
  const pairs = await Promise.all(requests);
  return pairs.flatMap((data) => [
    { month: data.currentPeriod.from.slice(0, 7), calls: metric(data, 'MET-01', false), tokens: metric(data, 'MET-03', false) },
    { month: data.previousPeriod.from.slice(0, 7), calls: metric(data, 'MET-01', true), tokens: metric(data, 'MET-03', true) },
  ]).slice(0, months).reverse();
}

function MonthBars({ points, kind }: { points: MonthPoint[]; kind: 'calls' | 'tokens' }) {
  const title = kind === 'calls' ? 'Chamadas de IA' : 'Tokens por chamada';
  const values = points.map((point) => point[kind]?.status === 'CONCLUSIVO' ? point[kind]?.valor : null);
  const maximum = Math.max(1, ...values.map((value) => value ?? 0));
  const ceiling = Math.ceil(maximum / 5) * 5;
  const format = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: kind === 'calls' ? 0 : 1 });
  return <section className="min-w-0 rounded-2xl bg-white p-5 sm:p-6" aria-label={title}>
    <div className="flex items-baseline justify-between gap-2"><h3 className="font-poppins text-lg font-semibold text-maestro-navy">{title}</h3><span className="text-[11px] uppercase tracking-wider text-slate-400">por mês</span></div>
    <div className="mt-6 flex h-64 gap-3" role="img" aria-label={`${title}: ${points.map((point, index) => `${point.month} ${values[index] === null ? 'inconclusivo' : format.format(values[index]!)}`).join('; ')}`}>
      <div className="flex w-12 shrink-0 flex-col justify-between pb-7 text-right text-[11px] tabular-nums text-slate-400"><span>{format.format(ceiling)}</span><span>{format.format(ceiling / 2)}</span><span>0</span></div>
      <div className="relative flex min-w-0 flex-1 items-end justify-around border-b border-slate-200 pb-7">
        <div className="pointer-events-none absolute inset-x-0 top-0 border-t border-dashed border-slate-200"/>
        <div className="pointer-events-none absolute inset-x-0 top-[calc(50%-14px)] border-t border-dashed border-slate-200"/>
        {points.map((point, index) => <div key={point.month} className="relative z-10 flex h-full min-w-0 flex-1 flex-col items-center justify-end px-1">
          {values[index] === null ? <span className="mb-1 text-[11px] text-slate-400">—</span> : <><strong className="mb-1 whitespace-nowrap text-[10px] font-semibold tabular-nums text-maestro-navy sm:text-xs">{format.format(values[index]!)}</strong><div className="w-full max-w-11 rounded-t-md bg-[#ffbc11]" style={{ height: `${Math.max(values[index]! > 0 ? 2 : 0, values[index]! / ceiling * 100)}%` }}/></>}
          <span className="absolute -bottom-7 text-[11px] capitalize text-slate-500">{new Date(`${point.month}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', timeZone: 'UTC' }).replace('.', '')}</span>
        </div>)}
      </div>
    </div>
    {values.some((value) => value === null) && <p className="mt-4 text-xs text-slate-500">— indica dados insuficientes para calcular o indicador.</p>}
  </section>;
}

function BudgetChart({ months }: { months: BudgetMonth[] }) {
  const money = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD', maximumFractionDigits: 0 });
  const axisMoney = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 });
  const totalBudget = months.every((month) => month.orcadoUsd !== null)
    ? months.reduce((sum, month) => sum + month.orcadoUsd!, 0) : null;
  const totalSpent = months.every((month) => month.executadoUsd !== null)
    ? months.reduce((sum, month) => sum + month.executadoUsd!, 0) : null;
  const maximum = Math.max(1, ...months.flatMap((month) => [month.orcadoUsd ?? 0, month.executadoUsd ?? 0]));
  const magnitude = 10 ** Math.floor(Math.log10(maximum * 1.15));
  const unit = [1, 2, 5, 10].find((step) => step * magnitude >= maximum * 1.15) ?? 10;
  const ceiling = unit * magnitude;
  const left = 82; const right = 970; const top = 24; const bottom = 245;
  const x = (index: number) => left + (index + 0.5) * (right - left) / months.length;
  const y = (value: number) => bottom - value / ceiling * (bottom - top);
  const budgetSegments: string[] = [];
  let currentSegment = '';
  months.forEach((month, index) => {
    if (month.orcadoUsd === null) {
      if (currentSegment) budgetSegments.push(currentSegment);
      currentSegment = '';
    } else {
      currentSegment += `${currentSegment ? ' L' : 'M'} ${x(index)} ${y(month.orcadoUsd)}`;
    }
  });
  if (currentSegment) budgetSegments.push(currentSegment);
  return <div className="rounded-2xl bg-white p-5 sm:p-6">
    <div className="grid gap-4 border-b border-slate-100 pb-5 sm:grid-cols-3">
      <div><p className="text-xs text-slate-500">Orçado no período</p><strong className="mt-1 block font-poppins text-xl text-maestro-navy">{totalBudget === null ? 'Inconclusivo' : money.format(totalBudget)}</strong></div>
      <div><p className="text-xs text-slate-500">Executado no período</p><strong className="mt-1 block font-poppins text-xl text-maestro-navy">{totalSpent === null ? 'Inconclusivo' : money.format(totalSpent)}</strong></div>
      <div><p className="text-xs text-slate-500">Diferença (orçado − executado)</p><strong className="mt-1 block font-poppins text-xl text-maestro-navy">{totalBudget === null || totalSpent === null ? 'Inconclusivo' : money.format(totalBudget - totalSpent)}</strong></div>
    </div>
    <div className="mt-5 flex flex-wrap gap-4 text-xs text-slate-600"><span className="flex items-center gap-2"><i className="h-3 w-3 rounded-sm bg-maestro-teal"/>Executado</span><span className="flex items-center gap-2"><i className="h-0 w-5 border-t-2 border-maestro-navy"/>Orçado</span></div>
    <div className="mt-5 overflow-x-auto">
      <svg className="h-auto min-w-[640px] w-full" viewBox="0 0 1000 292" role="img" aria-label={months.map((month) => `${month.mes}: orçado ${month.orcadoUsd === null ? 'inconclusivo' : money.format(month.orcadoUsd)}, executado ${month.executadoUsd === null ? 'inconclusivo' : money.format(month.executadoUsd)}`).join('; ')}>
        <text x="0" y="14" fill="#64748b" fontSize="12">USD</text>
        {[0, 1, 2, 3, 4].map((tick) => {
          const value = ceiling * tick / 4;
          return <g key={tick}><line x1={left} x2={right} y1={y(value)} y2={y(value)} stroke={tick === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={tick === 0 ? undefined : '4 5'}/><text x={left - 12} y={y(value) + 4} textAnchor="end" fill="#64748b" fontSize="12">{axisMoney.format(value)}</text></g>;
        })}
        <line x1={left} x2={left} y1={top} y2={bottom} stroke="#94a3b8"/>
        {months.map((month, index) => <g key={month.mes}>
          {month.executadoUsd !== null && <rect x={x(index) - 23} y={y(month.executadoUsd)} width="46" height={bottom - y(month.executadoUsd)} rx="4" fill="#0a837f"><title>{month.mes}: executado {money.format(month.executadoUsd)}</title></rect>}
          <text x={x(index)} y="272" textAnchor="middle" fill="#64748b" fontSize="13">{new Date(`${month.mes}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', year: '2-digit', timeZone: 'UTC' }).replace('.', '')}</text>
        </g>)}
        {budgetSegments.map((segment, index) => <path key={index} d={segment} fill="none" stroke="#002f2e" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round"/>)}
        {months.map((month, index) => month.orcadoUsd === null ? null : <circle key={month.mes} cx={x(index)} cy={y(month.orcadoUsd)} r="4" fill="#002f2e" stroke="white" strokeWidth="2"><title>{month.mes}: orçado {money.format(month.orcadoUsd)}</title></circle>)}
      </svg>
    </div>
    <p className="mt-4 text-xs text-slate-500">Valores em USD para toda a empresa. — indica mês sem orçamento cadastrado ou faturamento conclusivo.</p>
  </div>;
}

function PolicyTokensChart({ months }: { months: PolicyTokenMonth[] }) {
  const format = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 });
  const exact = new Intl.NumberFormat('pt-BR');
  const maximum = Math.max(1, ...months.map((month) => month.tokensForaPolitica ?? 0));
  const ceiling = Math.ceil(maximum * 1.1 / 5) * 5;
  const left = 82; const right = 970; const top = 25; const bottom = 235;
  const x = (index: number) => left + (index + 0.5) * (right - left) / months.length;
  const y = (value: number) => bottom - value / ceiling * (bottom - top);
  return <div className="rounded-2xl bg-white p-5 sm:p-6">
    <p className="text-sm text-slate-600">Volume de tokens em registros classificados fora da política, mês a mês.</p>
    <div className="mt-5 overflow-x-auto"><svg className="h-auto min-w-[640px] w-full" viewBox="0 0 1000 280" role="img" aria-label={months.map((month) => `${month.mes}: ${month.tokensForaPolitica === null ? 'inconclusivo' : `${exact.format(month.tokensForaPolitica)} tokens`}`).join('; ')}>
      <text x="0" y="14" fill="#64748b" fontSize="12">Tokens</text>
      {[0, 1, 2, 3, 4].map((tick) => { const value = ceiling * tick / 4; return <g key={tick}><line x1={left} x2={right} y1={y(value)} y2={y(value)} stroke={tick === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={tick === 0 ? undefined : '4 5'}/><text x={left - 12} y={y(value) + 4} textAnchor="end" fill="#64748b" fontSize="12">{format.format(value)}</text></g>; })}
      <line x1={left} x2={left} y1={top} y2={bottom} stroke="#94a3b8"/>
      {months.map((month, index) => <g key={month.mes}>
        {month.tokensForaPolitica === null ? <text x={x(index)} y={bottom - 12} textAnchor="middle" fill="#94a3b8" fontSize="16">—</text> : <>
          <rect x={x(index) - 26} y={y(month.tokensForaPolitica)} width="52" height={bottom - y(month.tokensForaPolitica)} rx="5" fill="#ff3d00"><title>{month.mes}: {exact.format(month.tokensForaPolitica)} tokens fora da política</title></rect>
          <text x={x(index)} y={Math.max(18, y(month.tokensForaPolitica) - 9)} textAnchor="middle" fill="#002f2e" fontSize="12" fontWeight="600">{format.format(month.tokensForaPolitica)}</text>
        </>}
        <text x={x(index)} y="263" textAnchor="middle" fill="#64748b" fontSize="13">{new Date(`${month.mes}-01T12:00:00Z`).toLocaleDateString('pt-BR', { month: 'short', year: '2-digit', timeZone: 'UTC' }).replace('.', '')}</text>
      </g>)}
    </svg></div>
    {months.some((month) => !month.classificacaoCompleta && month.chamadas > 0) && <p className="mt-2 text-xs text-[#a6421d]">A classificação de política tem cobertura parcial em pelo menos um mês; usos sem aprovação são tratados como fora da política.</p>}
    <p className="mt-2 text-xs text-slate-500">— indica ausência de chamadas ou tokens incompletos em usos fora da política.</p>
  </div>;
}

function ModelUsageCostChart({ models }: { models: ModelUsageCost[] }) {
  const billed = models.filter((item) => item.custoFaturadoUsd !== null);
  const meanCalls = billed.length ? billed.reduce((sum, item) => sum + item.chamadas, 0) / billed.length : 0;
  const meanCost = billed.length ? billed.reduce((sum, item) => sum + item.custoFaturadoUsd!, 0) / billed.length : 0;
  const deviation = (values: number[], mean: number) => values.length > 1
    ? Math.sqrt(values.reduce((sum, value) => sum + (value - mean) ** 2, 0) / values.length) : 0;
  const sdCalls = deviation(billed.map((item) => item.chamadas), meanCalls);
  const sdCost = deviation(billed.map((item) => item.custoFaturadoUsd!), meanCost);
  const point = (value: number, mean: number, sd: number) => sd === 0 ? 0 : Math.max(-2.5, Math.min(2.5, (value - mean) / sd));
  const money = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD', maximumFractionDigits: 2 });
  const number = new Intl.NumberFormat('pt-BR');
  const left = 92; const right = 740; const top = 38; const bottom = 350;
  const x = (z: number) => left + (z + 2.5) / 5 * (right - left);
  const y = (z: number) => bottom - (z + 2.5) / 5 * (bottom - top);
  return <div className="rounded-2xl bg-white p-5 sm:p-6">
    <p className="text-sm text-slate-600">Cada ponto representa um modelo. A posição compara chamadas e custo faturado em USD com a média dos modelos do período.</p>
    {billed.length === 0 ? <p className="mt-6 rounded-xl bg-slate-50 p-5 text-sm text-slate-600">Não há modelos com chamadas e faturamento USD completo neste período.</p> : <>
      <div className="mt-4 flex flex-wrap gap-x-5 gap-y-2 text-xs text-slate-500"><span>Acima das médias</span><span>Centro = média dos modelos</span><span>Z-score limitado visualmente a ±2,5</span></div>
      <div className="mt-3 grid gap-5 lg:grid-cols-[minmax(0,2fr)_minmax(260px,1fr)] lg:gap-7">
      <div className="min-w-0 overflow-x-auto"><svg className="h-auto min-w-[620px] w-full" viewBox="0 0 800 410" role="img" aria-label={billed.map((item) => `${item.ferramentaNome}, ${item.modeloNome}: ${number.format(item.chamadas)} chamadas e ${money.format(item.custoFaturadoUsd!)} faturados`).join('; ')}>
        <rect x={left} y={top} width={right-left} height={bottom-top} fill="#f8fafc" rx="8"/>
        {[-2, -1, 0, 1, 2].map((tick) => <g key={tick}><line x1={x(tick)} x2={x(tick)} y1={top} y2={bottom} stroke={tick === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={tick === 0 ? undefined : '4 5'}/><line x1={left} x2={right} y1={y(tick)} y2={y(tick)} stroke={tick === 0 ? '#94a3b8' : '#e2e8f0'} strokeDasharray={tick === 0 ? undefined : '4 5'}/><text x={x(tick)} y={bottom+20} textAnchor="middle" fill="#64748b" fontSize="11">{tick > 0 ? `+${tick}` : tick}σ</text><text x={left-12} y={y(tick)+4} textAnchor="end" fill="#64748b" fontSize="11">{tick > 0 ? `+${tick}` : tick}σ</text></g>)}
        <text x={(left+right)/2} y="402" textAnchor="middle" fill="#334155" fontSize="12">Chamadas · z-score vs média ({number.format(meanCalls)} chamadas)</text>
        <text transform={`translate(18 ${(top+bottom)/2}) rotate(-90)`} textAnchor="middle" fill="#334155" fontSize="12">Custo faturado USD · z-score vs média ({money.format(meanCost)})</text>
        {billed.map((item) => { const zx = point(item.chamadas, meanCalls, sdCalls); const zy = point(item.custoFaturadoUsd!, meanCost, sdCost); return <g key={`${item.ferramentaId}-${item.modeloId}`}>
          <circle cx={x(zx)} cy={y(zy)} r="7" fill="#ffbc11" stroke="#002f2e" strokeWidth="2"><title>{item.ferramentaNome} · {item.modeloNome}: {number.format(item.chamadas)} chamadas; {money.format(item.custoFaturadoUsd!)}</title></circle>
        </g>; })}
      </svg></div>
      <aside aria-label="Modelos e valores" className="border-t border-dashed border-slate-200 pt-4 lg:border-l lg:border-t-0 lg:pl-6 lg:pt-0">
        <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">Modelos no período</p>
        <div className="mt-2">{billed.map((item) => <div key={`${item.ferramentaId}-${item.modeloId}`} className="flex min-w-0 items-start gap-3 border-b border-slate-100 py-3"><i className="mt-1 h-2.5 w-2.5 shrink-0 rounded-full border border-maestro-navy/20 bg-[#ffbc11]"/><div className="min-w-0"><p className="break-words text-sm font-semibold text-maestro-navy">{item.modeloNome}</p><p className="mt-0.5 text-xs leading-relaxed text-slate-500">{item.ferramentaNome}<br/>{number.format(item.chamadas)} chamadas · {money.format(item.custoFaturadoUsd!)}</p></div></div>)}</div>
      </aside>
      </div>
    </>}
    {models.some((item) => item.custoFaturadoUsd === null) && <p className="mt-4 text-xs text-amber-800">{models.filter((item) => item.custoFaturadoUsd === null).length} modelo(s) sem faturamento USD atribuível e completo foram deixados fora da comparação de custo.</p>}
    {models.some((item) => item.registrosFaturamentoSemModelo > 0) && <p className="mt-2 text-xs text-amber-800">Há faturas sem modelo associado no período; por isso, o custo por modelo da ferramenta afetada fica inconclusivo.</p>}
    <p className="mt-2 text-xs text-slate-500">Faturamento é agregado por mês, ferramenta e modelo; não é custo por chamada. O filtro de departamento não se aplica às faturas. Os quadrantes comparam os modelos deste período, não limites de política.</p>
  </div>;
}

function EstimatedSpendEmployeesChart({ employees }: { employees: EstimatedSpendEmployee[] }) {
  const money = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'USD', minimumFractionDigits: 2, maximumFractionDigits: 2 });
  const number = new Intl.NumberFormat('pt-BR');
  const priced = employees.filter((item) => item.custoEstimadoUsd !== null).slice(0, 10);
  const maximum = Math.max(0, ...priced.map((item) => item.custoEstimadoUsd ?? 0));
  return <div className="rounded-2xl bg-white p-5 sm:p-6">
    <div className="flex flex-wrap items-start justify-between gap-3"><div><p className="text-sm text-slate-600">Estimativa por colaborador no período selecionado, somando tokens de entrada e saída.</p><p className="mt-1 text-xs text-slate-500">Preço cadastrado por modelo × tokens registrados · USD</p></div><span className="rounded-full bg-[#e8f3ef] px-3 py-1 text-[11px] font-semibold text-[#176b58]">Estimado</span></div>
    {priced.length === 0 ? <p className="mt-6 rounded-xl bg-slate-50 p-5 text-sm text-slate-600">Não há estimativas completas para exibir neste período.</p> : <>
      <div className="mt-5 space-y-4">{priced.map((item, index) => <div key={item.colaboradorId}>
        <div className="mb-1.5 flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1"><span className="min-w-0 truncate text-sm font-semibold text-maestro-navy"><span className="mr-2 text-xs font-medium tabular-nums text-slate-400">{String(index + 1).padStart(2, '0')}</span>{item.colaboradorNome}</span><strong className="shrink-0 text-sm tabular-nums text-maestro-navy">{money.format(item.custoEstimadoUsd!)}</strong></div>
        <div className="h-2.5 overflow-hidden rounded-full bg-slate-100" role="img" aria-label={`${item.colaboradorNome}: ${money.format(item.custoEstimadoUsd!)} estimados`}><div className="h-full rounded-full bg-maestro-teal transition-[width] duration-500" style={{ width: `${maximum > 0 ? item.custoEstimadoUsd! / maximum * 100 : 0}%` }}/></div>
        <p className="mt-1 text-[11px] text-slate-500">{number.format(item.chamadas)} chamadas · {number.format(item.tokens)} tokens</p>
      </div>)}</div>
      {priced.length > 1 && <p className="mt-3 text-[11px] text-slate-400">Exibindo até os 10 maiores valores estimados.</p>}
    </>}
    {employees.some((item) => item.registrosSemPreco > 0) && <p className="mt-4 text-xs text-amber-800">{employees.filter((item) => item.registrosSemPreco > 0).length} colaborador(es) têm registros cujo preço do modelo está incompleto; esses valores não entram no ranking.</p>}
    <p className="mt-2 text-xs text-slate-500">É uma estimativa com os preços atualmente cadastrados no catálogo, não o valor da fatura. O sistema não guarda histórico de preços; períodos passados usam o preço atual. Assinaturas, descontos e outros componentes podem fazer o faturado ser diferente.</p>
  </div>;
}

function AdoptionBubbles({ departments }: { departments: DepartmentAdoption[] }) {
  const ordered = [...departments].sort((a, b) => (b.percentual ?? -1) - (a.percentual ?? -1));
  const chartRef = useRef<HTMLDivElement>(null);
  const [chartWidth, setChartWidth] = useState(700);
  useEffect(() => {
    const element = chartRef.current;
    if (!element) return;
    const update = () => setChartWidth(element.clientWidth || 700);
    update();
    if (typeof ResizeObserver === 'undefined') return;
    const observer = new ResizeObserver(update);
    observer.observe(element);
    return () => observer.disconnect();
  }, [ordered.length]);
  const layout = adoptionBubbleLayout(ordered.map((item) => ({ id: item.departamentoId, percent: item.percentual })), chartWidth);
  const byId = new Map(ordered.map((item) => [item.departamentoId, item]));
  return <div className="rounded-2xl bg-white p-5 sm:p-6">
    <div className="flex flex-wrap items-center justify-between gap-2"><p className="text-sm text-slate-600">Colaboradores ativos hoje que utilizaram IA no período selecionado, por departamento.</p><span className="rounded-full bg-slate-100 px-3 py-1 text-[11px] font-semibold text-slate-600">Visão atual</span></div>
    {ordered.length === 0 ? <p className="mt-6 text-sm text-slate-500">Nenhum departamento ativo encontrado.</p> : <>
      <div className="mt-6 grid gap-6 lg:grid-cols-[minmax(0,1fr)_280px] lg:gap-8">
        <div ref={chartRef} className="relative min-w-0 overflow-hidden" style={{ height: layout.height }} role="img" aria-label={ordered.map((item) => `${item.departamentoNome}: ${item.percentual === null ? 'inconclusivo' : `${item.percentual}%`}`).join('; ')}>
          {layout.bubbles.map((bubble, index) => {
            const item = byId.get(bubble.id)!;
            return <div key={item.departamentoId} className="absolute flex flex-col items-center justify-center rounded-full text-maestro-navy transition-transform duration-200 hover:scale-105" style={{ width: bubble.size, height: bubble.size, left: bubble.x - bubble.size / 2, top: bubble.y - bubble.size / 2, backgroundColor: ['#dce9bd', '#d2eee8', '#fff0c3', '#e9e5d7', '#d8e8e4'][index % 5] }} title={`${item.departamentoNome}: ${item.colaboradoresComUso} de ${item.colaboradoresAtivos} colaboradores ativos com uso`}>
              <strong className="font-poppins text-[clamp(1rem,2vw,1.5rem)] font-semibold tabular-nums">{item.percentual === null ? '—' : `${new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 }).format(item.percentual)}%`}</strong>
              {bubble.size >= 100 && <span className="mt-1 max-w-[78%] break-words text-center text-[10px] font-semibold leading-tight sm:text-[11px]">{item.departamentoNome}</span>}
            </div>;
          })}
        </div>
        <div className="border-t border-dashed border-slate-200 pt-4 lg:border-l lg:border-t-0 lg:pl-6 lg:pt-0"><p className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">Pessoas por departamento</p>{ordered.map((item, index) => <div key={item.departamentoId} className="flex items-center justify-between gap-3 border-b border-slate-100 py-3 text-xs"><span className="flex min-w-0 items-center gap-2 font-semibold text-maestro-navy"><i className="h-2.5 w-2.5 shrink-0 rounded-full border border-maestro-navy/15" style={{ backgroundColor: ['#dce9bd', '#d2eee8', '#fff0c3', '#e9e5d7', '#d8e8e4'][index % 5] }}/><span className="truncate">{item.departamentoNome}</span></span><span className="whitespace-nowrap tabular-nums text-slate-500">{item.colaboradoresComUso} de {item.colaboradoresAtivos}</span></div>)}</div>
      </div>
    </>}
    <p className="mt-4 text-xs text-slate-500">A base de colaboradores é o estado atual do cadastro. Use a visão histórica para comparar períodos com vínculos registrados.</p>
  </div>;
}

function AdoptionDumbbell({ history }: { history: AdoptionHistory }) {
  const percent = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
  if (!history.historicoDisponivel) return <div className="rounded-2xl bg-white p-6 text-sm text-slate-600" role="status">
    <p className="font-semibold text-maestro-navy">Histórico ainda indisponível para estes períodos.</p>
    <p className="mt-2">O registro de vínculos começou em {new Date(history.inicioHistoricoConfiavel).toLocaleDateString('pt-BR')}. A comparação ficará disponível quando os dois períodos selecionados estiverem inteiramente cobertos por esse registro.</p>
  </div>;
  return <div className="rounded-2xl bg-white p-5 sm:p-6">
    <div className="flex flex-wrap items-center justify-between gap-3 text-xs text-slate-500"><span>Período anterior: {new Date(history.inicioAnterior).toLocaleDateString('pt-BR')} a {new Date(new Date(history.inicioAtual).getTime() - 86400000).toLocaleDateString('pt-BR')}</span><span>Período escolhido: {new Date(history.inicioAtual).toLocaleDateString('pt-BR')} a {new Date(new Date(history.fimAtual).getTime() - 86400000).toLocaleDateString('pt-BR')}</span></div>
    <div className="mt-5 flex gap-5 text-xs"><span className="flex items-center gap-2"><i className="h-3 w-3 rounded-full bg-slate-400"/>Anterior</span><span className="flex items-center gap-2"><i className="h-3 w-3 rounded-full bg-maestro-teal"/>Escolhido</span></div>
    <div className="mt-6 space-y-6">{history.departamentos.map((item) => <div key={item.departamentoId}>
      <div className="flex flex-wrap justify-between gap-2 text-xs"><strong className="text-maestro-navy">{item.departamentoNome}</strong><span className="tabular-nums text-slate-500">{item.percentualAnterior === null ? '—' : `${percent.format(item.percentualAnterior)}%`} → {item.percentualAtual === null ? '—' : `${percent.format(item.percentualAtual)}%`}</span></div>
      <div className="relative mt-3 h-6 border-x border-slate-200 bg-slate-50" role="img" aria-label={`${item.departamentoNome}: anterior ${item.percentualAnterior === null ? 'inconclusivo' : `${item.percentualAnterior}%`}, escolhido ${item.percentualAtual === null ? 'inconclusivo' : `${item.percentualAtual}%`}`}>
        <div className="absolute inset-x-0 top-1/2 border-t border-slate-200"/>
        {item.percentualAnterior !== null && item.percentualAtual !== null && <div className="absolute top-1/2 border-t-[3px] border-maestro-teal" style={{ left: `${Math.min(item.percentualAnterior, item.percentualAtual)}%`, width: `${Math.abs(item.percentualAtual - item.percentualAnterior)}%` }} />}
        {item.percentualAnterior !== null && <i className="absolute top-1/2 h-3 w-3 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-white bg-slate-400 shadow-sm" style={{ left: `${item.percentualAnterior}%` }} />}
        {item.percentualAtual !== null && <i className="absolute top-1/2 h-4 w-4 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-white bg-maestro-teal shadow-sm" style={{ left: `${item.percentualAtual}%` }} />}
      </div>
    </div>)}</div>
    <div className="mt-3 flex justify-between text-[11px] text-slate-400"><span>0%</span><span>25%</span><span>50%</span><span>75%</span><span>100%</span></div>
    <p className="mt-5 text-xs text-slate-500">Cada período considera os colaboradores ativos e vinculados ao departamento no seu último dia. — indica departamento sem colaboradores ativos.</p>
  </div>;
}

export function AdminAnalyticsDashboard() {
  const user = useAuthStore((state) => state.user);
  const previousMonth = new Date(new Date().getFullYear(), new Date().getMonth() - 1, 1);
  const lastCompleteMonth = `${previousMonth.getFullYear()}-${String(previousMonth.getMonth() + 1).padStart(2, '0')}`;
  const [referenceMonth, setReferenceMonth] = useState(lastCompleteMonth);
  const [months, setMonths] = useState(6);
  const [departmentId, setDepartmentId] = useState('');
  const [toolId, setToolId] = useState('');
  const [departments, setDepartments] = useState<DepartmentRecord[]>([]);
  const [tools, setTools] = useState<DashboardFilterOption[]>([]);
  const [points, setPoints] = useState<MonthPoint[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [filterError, setFilterError] = useState(false);
  const [budget, setBudget] = useState<BudgetMonth[]>([]);
  const [budgetLoading, setBudgetLoading] = useState(true);
  const [budgetError, setBudgetError] = useState(false);
  const [policyTokens, setPolicyTokens] = useState<PolicyTokenMonth[]>([]);
  const [policyLoading, setPolicyLoading] = useState(true);
  const [policyError, setPolicyError] = useState(false);
  const [modelUsageCosts, setModelUsageCosts] = useState<ModelUsageCost[]>([]);
  const [modelCostsLoading, setModelCostsLoading] = useState(true);
  const [modelCostsError, setModelCostsError] = useState(false);
  const [estimatedSpendEmployees, setEstimatedSpendEmployees] = useState<EstimatedSpendEmployee[]>([]);
  const [estimatedSpendLoading, setEstimatedSpendLoading] = useState(true);
  const [estimatedSpendError, setEstimatedSpendError] = useState(false);
  const [adoption, setAdoption] = useState<DepartmentAdoption[]>([]);
  const [adoptionLoading, setAdoptionLoading] = useState(true);
  const [adoptionError, setAdoptionError] = useState(false);
  const [adoptionView, setAdoptionView] = useState<'current' | 'history'>('current');
  const [adoptionHistory, setAdoptionHistory] = useState<AdoptionHistory | null>(null);
  const [historyLoading, setHistoryLoading] = useState(false);
  const [historyError, setHistoryError] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    async function loadFilters() {
      const [options, departmentPages] = await Promise.all([
        getAdminDashboardFilterOptions(controller.signal),
        (async () => {
          const all: DepartmentRecord[] = [];
          let page = 0; let totalPages = 1;
          while (page < totalPages) {
            const result = await listDepartments({ pagina: page, tamanho: 100, ordenarPor: 'nome', crescente: true }, controller.signal);
            all.push(...result.itens.filter((item) => item.ativo));
            totalPages = result.totalPaginas; page += 1;
          }
          return all;
        })(),
      ]);
      if (!controller.signal.aborted) { setTools(options.tools); setDepartments(departmentPages); }
    }
    void loadFilters().catch(() => { if (!controller.signal.aborted) setFilterError(true); });
    return () => controller.abort();
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true); setError(null); setPoints([]);
    void loadSeries(referenceMonth, months, departmentId, toolId, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setPoints(result); })
      .catch((failure: unknown) => { if (!controller.signal.aborted) setError(failure); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [referenceMonth, months, departmentId, toolId]);

  useEffect(() => {
    if (!user?.company?.id) return;
    const controller = new AbortController();
    setBudgetLoading(true); setBudgetError(false); setBudget([]);
    void getBudgetSeries(user.company.id, shiftMonth(referenceMonth, 1 - months), referenceMonth, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setBudget(result); })
      .catch(() => { if (!controller.signal.aborted) setBudgetError(true); })
      .finally(() => { if (!controller.signal.aborted) setBudgetLoading(false); });
    return () => controller.abort();
  }, [user?.company?.id, referenceMonth, months]);

  useEffect(() => {
    if (!user?.company?.id) return;
    const controller = new AbortController();
    setModelCostsLoading(true); setModelCostsError(false); setModelUsageCosts([]);
    void getModelUsageCost(user.company.id, shiftMonth(referenceMonth, 1 - months), referenceMonth, toolId, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setModelUsageCosts(result); })
      .catch(() => { if (!controller.signal.aborted) setModelCostsError(true); })
      .finally(() => { if (!controller.signal.aborted) setModelCostsLoading(false); });
    return () => controller.abort();
  }, [user?.company?.id, referenceMonth, months, toolId]);

  useEffect(() => {
    if (!user?.company?.id) return;
    const controller = new AbortController();
    setEstimatedSpendLoading(true); setEstimatedSpendError(false); setEstimatedSpendEmployees([]);
    void getEstimatedSpendEmployees(user.company.id, shiftMonth(referenceMonth, 1 - months), referenceMonth,
      departmentId, toolId, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setEstimatedSpendEmployees(result); })
      .catch(() => { if (!controller.signal.aborted) setEstimatedSpendError(true); })
      .finally(() => { if (!controller.signal.aborted) setEstimatedSpendLoading(false); });
    return () => controller.abort();
  }, [user?.company?.id, referenceMonth, months, departmentId, toolId]);

  useEffect(() => {
    if (!user?.company?.id) return;
    const controller = new AbortController();
    setPolicyLoading(true); setPolicyError(false); setPolicyTokens([]);
    void getPolicyTokenSeries(user.company.id, shiftMonth(referenceMonth, 1 - months),
      referenceMonth, departmentId, toolId, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setPolicyTokens(result); })
      .catch(() => { if (!controller.signal.aborted) setPolicyError(true); })
      .finally(() => { if (!controller.signal.aborted) setPolicyLoading(false); });
    return () => controller.abort();
  }, [user?.company?.id, referenceMonth, months, departmentId, toolId]);

  useEffect(() => {
    if (!user?.company?.id || adoptionView !== 'history') return;
    const controller = new AbortController();
    setHistoryLoading(true); setHistoryError(false); setAdoptionHistory(null);
    void getAdoptionHistory(user.company.id, referenceMonth, months, departmentId, toolId, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setAdoptionHistory(result); })
      .catch(() => { if (!controller.signal.aborted) setHistoryError(true); })
      .finally(() => { if (!controller.signal.aborted) setHistoryLoading(false); });
    return () => controller.abort();
  }, [user?.company?.id, referenceMonth, months, departmentId, toolId, adoptionView]);

  useEffect(() => {
    if (!user?.company?.id) return;
    const controller = new AbortController();
    setAdoptionLoading(true); setAdoptionError(false); setAdoption([]);
    void getDepartmentAdoption(user.company.id, shiftMonth(referenceMonth, 1 - months),
      referenceMonth, departmentId, toolId, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setAdoption(result); })
      .catch(() => { if (!controller.signal.aborted) setAdoptionError(true); })
      .finally(() => { if (!controller.signal.aborted) setAdoptionLoading(false); });
    return () => controller.abort();
  }, [user?.company?.id, referenceMonth, months, departmentId, toolId]);

  if (!user) return null;
  const failure = error ? dashboardFailure(error) : null;
  return <AppShell user={user}><main className="mx-auto max-w-[1200px] pb-12">
    <header><p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-maestro-teal">Análises / Dashboard</p><h1 className="mt-2 font-poppins text-4xl font-semibold tracking-tight text-maestro-navy">Os dados em perspectiva.</h1></header>
    <div className="mt-6 flex flex-wrap gap-3 rounded-2xl bg-white p-4">
      <label className="text-xs text-slate-600">Até o mês<input aria-label="Mês de referência do dashboard" type="month" max={lastCompleteMonth} value={referenceMonth} onChange={(event) => { if (event.target.value) setReferenceMonth(event.target.value); }} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"/></label>
      <label className="text-xs text-slate-600">Período<select aria-label="Período do dashboard" value={months} onChange={(event) => setMonths(Number(event.target.value))} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value={3}>3 meses</option><option value={6}>6 meses</option></select></label>
      <label className="text-xs text-slate-600">Departamento<select aria-label="Departamento do dashboard" value={departmentId} onChange={(event) => setDepartmentId(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="">Toda a empresa</option>{departments.map((item) => <option key={item.id} value={item.id}>{item.nome}</option>)}</select></label>
      <label className="text-xs text-slate-600">Ferramenta<select aria-label="Ferramenta do dashboard" value={toolId} onChange={(event) => setToolId(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="">Todas</option>{tools.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}</select></label>
      {filterError && <p role="alert" className="self-end text-xs text-rose-700">Não foi possível carregar todas as opções de filtro.</p>}
    </div>
    <section className="mt-8" aria-labelledby="usage-title"><div className="mb-4 flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">01.</span><h2 id="usage-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Como o uso está mudando?</h2></div>
      {loading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando evolução mensal…</p> : failure ? <div role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">{failure.message}</div> : <div className="grid gap-4 lg:grid-cols-2"><MonthBars points={points} kind="calls"/><MonthBars points={points} kind="tokens"/></div>}
    </section>
    <section className="mt-9" aria-labelledby="adoption-title"><div className="mb-4 flex flex-wrap items-center justify-between gap-3"><div className="flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">02.</span><h2 id="adoption-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Quem está usando IA?</h2></div><div className="flex rounded-lg bg-white p-1 text-xs" role="tablist" aria-label="Visão de adoção"><button type="button" role="tab" aria-selected={adoptionView === 'current'} onClick={() => setAdoptionView('current')} className={`rounded-md px-3 py-2 ${adoptionView === 'current' ? 'bg-maestro-navy text-white' : 'text-slate-600'}`}>Atual</button><button type="button" role="tab" aria-selected={adoptionView === 'history'} onClick={() => setAdoptionView('history')} className={`rounded-md px-3 py-2 ${adoptionView === 'history' ? 'bg-maestro-navy text-white' : 'text-slate-600'}`}>Histórica</button></div></div>
      {adoptionView === 'current' ? adoptionLoading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando adoção por departamento…</p> : adoptionError ? <p role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar a adoção por departamento.</p> : <AdoptionBubbles departments={adoption}/> : historyLoading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando histórico de adoção…</p> : historyError || !adoptionHistory ? <p role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar o histórico de adoção.</p> : <AdoptionDumbbell history={adoptionHistory}/>}
    </section>
    <section className="mt-9" aria-labelledby="budget-title"><div className="mb-4 flex flex-wrap items-baseline justify-between gap-2"><div className="flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">03.</span><h2 id="budget-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Orçado × executado</h2></div><span className="text-xs text-slate-500">Empresa inteira · filtros de departamento e ferramenta não se aplicam</span></div>
      {budgetLoading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando orçamento…</p> : budgetError ? <p role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar o orçamento.</p> : <BudgetChart months={budget}/>}
    </section>
    <section className="mt-9" aria-labelledby="models-title"><div className="mb-4 flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">04.</span><h2 id="models-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Quais modelos concentram uso e custo?</h2></div>
      {modelCostsLoading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando uso e custo por modelo…</p> : modelCostsError ? <p role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar uso e custo por modelo.</p> : <ModelUsageCostChart models={modelUsageCosts}/>}
    </section>
    <section className="mt-9" aria-labelledby="employee-spend-title"><div className="mb-4 flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">05.</span><h2 id="employee-spend-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Gasto estimado por colaborador</h2></div>
      {estimatedSpendLoading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando estimativa por colaborador…</p> : estimatedSpendError ? <p role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar a estimativa por colaborador.</p> : <EstimatedSpendEmployeesChart employees={estimatedSpendEmployees}/>}
    </section>
    <section className="mt-9" aria-labelledby="policy-tokens-title"><div className="mb-4 flex items-baseline gap-3"><span className="font-poppins text-2xl font-semibold text-slate-300">06.</span><h2 id="policy-tokens-title" className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">Tokens em uso fora da política</h2></div>
      {policyLoading ? <p role="status" className="rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando tokens…</p> : policyError ? <p role="alert" className="rounded-2xl bg-white p-6 text-sm text-rose-700">Não foi possível carregar os tokens fora da política.</p> : <PolicyTokensChart months={policyTokens}/>}
    </section>
  </main></AppShell>;
}
