import { useEffect, useState } from 'react';
import { Info, Lightbulb, RefreshCw } from 'lucide-react';
import { AppShell } from '../../components/layout/AppShell';
import { deriveDashboardRiskSignals, deriveMetricTrend, type MetricTrend } from '../../components/analytics/dashboardInsights';
import { dashboardFailure, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { getAdminDashboard, type DashboardData, type DashboardMetric, type DashboardPeriod, type MetricSnapshot } from '../../services/dashboards';
import { listDepartments, type DepartmentRecord } from '../../services/departments';
import { useAuthStore } from '../../store/authStore';

type Group = 'use' | 'cost' | 'risk';
const groups: Record<Group, { label: string; question: string; color: string; ids: string[] }> = {
  use: { label: 'Uso e adoção', question: 'Como a IA está sendo utilizada?', color: '#ffbc11', ids: ['MET-02', 'MET-01', 'MET-03', 'MET-04'] },
  cost: { label: 'Custos e orçamento', question: 'Como estão os recursos da empresa?', color: '#0a837f', ids: ['MET-07', 'MET-05', 'MET-06'] },
  risk: { label: 'Política e segurança', question: 'Onde precisamos de atenção?', color: '#ff3d00', ids: ['MET-09', 'MET-10'] },
};
const definitions: Record<string, { name: string; unit: string; meaning: string }> = {
  'MET-01': { name: 'Chamadas de IA', unit: 'chamadas', meaning: 'Quantidade de chamadas registradas no período. Volume não mede produtividade.' },
  'MET-02': { name: 'Adoção de IA', unit: 'dos colaboradores ativos', meaning: 'Percentual de colaboradores atualmente ativos com uso registrado no período. Não mede frequência nem produtividade.' },
  'MET-03': { name: 'Tokens por chamada', unit: 'tokens por chamada', meaning: 'Total de tokens dividido pela quantidade de chamadas, quando a cobertura de tokens está completa.' },
  'MET-04': { name: 'Chamadas bem-sucedidas', unit: 'das chamadas', meaning: 'Percentual de chamadas com sucesso técnico. Não avalia se a resposta foi útil.' },
  'MET-05': { name: 'Custo total', unit: 'USD no período', meaning: 'Custo faturado em dólares para a empresa no período completo.' },
  'MET-06': { name: 'Custo por chamada', unit: 'USD por chamada', meaning: 'Custo total dividido pelas chamadas. Disponível apenas quando o faturamento é conclusivo.' },
  'MET-07': { name: 'Orçamento consumido', unit: 'do orçamento', meaning: 'Custo registrado dividido pelo orçamento cadastrado no período.' },
  'MET-09': { name: 'Uso fora da política', unit: 'das chamadas', meaning: 'Parcela das chamadas classificadas fora das políticas de uso.' },
  'MET-10': { name: 'Eventos de segurança', unit: 'eventos por 10 mil chamadas', meaning: 'Taxa de eventos de segurança por 10 mil chamadas. Eventos não são necessariamente incidentes.' },
};
const metricActions: Record<string, { inspect: string; onIncrease?: string; onDecrease?: string }> = {
  'MET-01': {
    inspect: 'Compare o volume por departamento e confira se o sucesso técnico acompanhou o uso.',
    onIncrease: 'Identifique quais departamentos concentraram o aumento e confira se o sucesso técnico acompanhou o volume.',
  },
  'MET-02': {
    inspect: 'Compare a adoção por departamento e converse com as equipes para identificar onde orientação ou acesso fariam diferença.',
    onDecrease: 'Identifique os departamentos com menor adoção e confirme com as equipes se houve mudança de acesso ou de necessidade.',
  },
  'MET-03': {
    inspect: 'Compare a média por departamento e verifique se as equipes usam IA para atividades de complexidade semelhante.',
    onIncrease: 'Amostre tarefas comparáveis e verifique se houve mudança de modelo, tamanho das entradas ou extensão das respostas antes de ajustar limites.',
  },
  'MET-04': {
    inspect: 'Use a taxa como referência de estabilidade técnica e revise uma amostra dos erros quando houver falhas.',
    onDecrease: 'Revise os registros de erro do período e identifique se as falhas se concentram em uma ferramenta ou tipo de operação.',
  },
  'MET-05': {
    inspect: 'Concilie o valor com o faturamento do período e confira a utilização do orçamento.',
    onIncrease: 'Compare o volume de chamadas e o custo por chamada para investigar se o gasto acompanhou maior uso ou mudou por chamada.',
  },
  'MET-06': {
    inspect: 'Compare períodos com faturamento completo e verifique se o conjunto de ferramentas e tarefas é semelhante.',
    onIncrease: 'Confira as faturas e a composição do uso por ferramenta antes de renegociar preços ou alterar o modelo utilizado.',
  },
};

function metricDecision(data: DashboardData, id: string, current: MetricSnapshot | null, trend: MetricTrend | null) {
  if (current?.status !== 'CONCLUSIVO' || current.valor === null || current.valor < 0) {
    return {
      title: 'Verificar os dados antes de decidir',
      action: current?.cobertura.observacao ?? 'Confira a cobertura da fonte para este indicador e período.',
    };
  }

  const signal = deriveDashboardRiskSignals(data).find((item) => item.metricId === id);
  switch (id) {
    case 'MET-07':
      return signal?.state === 'warning' || signal?.state === 'critical'
        ? { title: 'Revisar o orçamento com FinOps', action: 'Confira a fatura e o orçamento cadastrados para o período antes de decidir se é preciso ajustar o limite ou o consumo.' }
        : { title: 'Acompanhar o orçamento', action: 'Use o resultado como referência e acompanhe a utilização no próximo fechamento.' };
    case 'MET-09':
      return signal?.state === 'risk'
        ? { title: 'Revisar as chamadas fora da política', action: 'Confira as aprovações de ferramentas e departamentos e valide as exceções com os responsáveis.' }
        : { title: 'Manter o acompanhamento da política', action: 'O período analisado teve zero chamadas classificadas fora da política. Continue acompanhando a cobertura da classificação.' };
    case 'MET-10':
      return signal?.state === 'risk'
        ? { title: 'Fazer a triagem dos eventos de segurança', action: 'Encaminhe os eventos do período para a equipe de segurança classificar quais exigem investigação.' }
        : { title: 'Manter o monitoramento de segurança', action: 'A taxa de eventos do período foi zero. Continue acompanhando a cobertura dos registros.' };
    default: {
      const actions = metricActions[id];
      const action = trend?.direction === 'increase' ? actions.onIncrease
        : trend?.direction === 'decrease' ? actions.onDecrease : undefined;
      return { title: 'Próximo passo sugerido', action: action ?? actions.inspect };
    }
  }
}

const percent = new Set(['MET-02', 'MET-04', 'MET-07', 'MET-09']);
const number = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 2 });
function display(metricId: string, snapshot: MetricSnapshot | null) {
  if (!snapshot || snapshot.status !== 'CONCLUSIVO' || snapshot.valor === null) return 'Inconclusivo';
  const value = number.format(snapshot.valor);
  if (percent.has(metricId)) return `${value}%`;
  if (metricId === 'MET-05' || metricId === 'MET-06') return `US$ ${value}`;
  return value;
}
function barWidth(value: number, maximum: number) { return `${Math.max(0, Math.min(100, value / maximum * 100))}%`; }

export function AdminMetricsPage() {
  const user = useAuthStore((state) => state.user);
  const [group, setGroup] = useState<Group>('use');
  const [selected, setSelected] = useState('MET-02');
  const [period, setPeriod] = useState<DashboardPeriod>('MONTHLY');
  const [referenceMonth, setReferenceMonth] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [departments, setDepartments] = useState<DepartmentRecord[]>([]);
  const [departmentError, setDepartmentError] = useState(false);
  const [showMeaning, setShowMeaning] = useState(false);
  const previousMonth = new Date(new Date().getFullYear(), new Date().getMonth() - 1, 1);
  const lastCompleteMonth = `${previousMonth.getFullYear()}-${String(previousMonth.getMonth() + 1).padStart(2, '0')}`;
  const { dashboard, loading, error, retry } = useDashboardQuery(getAdminDashboard, {
    period, ...(referenceMonth ? { referenceMonth } : {}), ...(departmentId && group !== 'cost' ? { departmentId } : {}),
  });
  useEffect(() => {
    const controller = new AbortController();
    async function load() {
      const items: DepartmentRecord[] = [];
      let page = 0; let totalPages = 1;
      while (page < totalPages) {
        const result = await listDepartments({ pagina: page, tamanho: 100, ordenarPor: 'nome', crescente: true }, controller.signal);
        items.push(...result.itens.filter((item) => item.ativo));
        totalPages = result.totalPaginas; page += 1;
      }
      if (!controller.signal.aborted) setDepartments(items);
    }
    void load().catch(() => { if (!controller.signal.aborted) setDepartmentError(true); });
    return () => controller.abort();
  }, []);
  if (!user) return null;
  const data = dashboard as DashboardData | null;
  const metric = data?.metrics.find((item) => item.metricId === selected) as DashboardMetric | undefined;
  const current = metric?.atual ?? null;
  const prior = metric?.anterior ?? null;
  const comparable = Boolean(metric && current?.status === 'CONCLUSIVO' && prior?.status === 'CONCLUSIVO'
    && current.valor !== null && prior.valor !== null && current.unidade === prior.unidade
    && data?.formulaVersion === data?.previousFormulaVersion);
  const maximum = percent.has(selected) ? 100 : Math.max(current?.valor ?? 0, prior?.valor ?? 0, 1) * 1.08;
  const failure = error ? dashboardFailure(error) : null;
  const currentValue = display(selected, current);
  const trend = metric && data ? deriveMetricTrend(metric, data.formulaVersion, data.previousFormulaVersion) : null;
  const chosenGroup = groups[group];
  const decision = data ? metricDecision(data, selected, current, trend) : null;

  return <AppShell user={user}><section className="mx-auto max-w-[1120px] pb-10">
    <p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-maestro-teal">Análises / Métricas</p>
    <h1 className="mt-2 font-poppins text-4xl font-semibold tracking-tight text-maestro-navy">O que você quer entender?</h1>
    <p className="mt-2 text-sm text-slate-500">Escolha uma pergunta e examine os indicadores relacionados.</p>
    <div className="mt-6 flex flex-wrap gap-2 border-b border-slate-200 pb-3" role="tablist" aria-label="Área da análise">
      {(Object.keys(groups) as Group[]).map((key) => <button key={key} type="button" role="tab" aria-selected={group === key} onClick={() => { setGroup(key); setSelected(groups[key].ids[0]); }} className={`rounded-lg px-4 py-2.5 text-sm font-semibold ${group === key ? 'bg-maestro-navy text-white' : 'text-slate-600 hover:bg-white'}`}>{groups[key].label}</button>)}
    </div>
    <div className="mt-5 flex flex-wrap gap-3 rounded-xl bg-white p-4">
      <label className="text-xs text-slate-600">Mês de referência<input aria-label="Mês de referência das métricas" type="month" max={lastCompleteMonth} value={referenceMonth || lastCompleteMonth} onChange={(event) => setReferenceMonth(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"/></label>
      <label className="text-xs text-slate-600">Período<select aria-label="Período das métricas" value={period} onChange={(event) => setPeriod(event.target.value as DashboardPeriod)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="MONTHLY">Mês escolhido</option><option value="BIMONTHLY">2 meses incluindo o escolhido</option><option value="QUARTERLY">3 meses incluindo o escolhido</option><option value="SEMESTERLY">6 meses incluindo o escolhido</option></select></label>
      {group !== 'cost' && <label className="text-xs text-slate-600">Departamento<select aria-label="Departamento das métricas" value={departmentId} onChange={(event) => setDepartmentId(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="">Toda a empresa</option>{departments.map((department) => <option key={department.id} value={department.id}>{department.nome}</option>)}</select></label>}
      {departmentError && <span role="alert" className="self-end text-xs text-rose-700">Não foi possível carregar os departamentos.</span>}
    </div>
    {group === 'cost' && departmentId && <p className="mt-2 text-xs text-slate-500">Custos exibidos para toda a empresa; não há atribuição financeira confiável por departamento.</p>}
    <div className="mt-6 flex flex-wrap items-center justify-between gap-3"><h2 className="font-poppins text-2xl font-semibold tracking-tight text-maestro-navy">{chosenGroup.question}</h2><span className="text-xs text-slate-500">{data?.currentPeriod.label ?? ''}</span></div>
    {loading ? <p role="status" className="mt-5 rounded-2xl bg-white p-6 text-sm text-slate-500">Carregando indicadores…</p> : failure ? <div role="alert" className="mt-5 rounded-2xl bg-white p-6 text-sm text-rose-700">{failure.message}{failure.retry && <button type="button" onClick={() => void retry()} className="ml-3 inline-flex items-center gap-1 underline"><RefreshCw size={14}/> Tentar novamente</button>}</div> : data ? <>
      <div className="mt-5 grid gap-5 lg:grid-cols-[minmax(0,1fr)_260px]">
        <section className="rounded-2xl bg-white p-6" aria-label={`Indicador ${definitions[selected].name}`}>
          <p className="text-sm text-slate-500">{definitions[selected].name}</p>
          <p className="mt-2 font-poppins text-5xl font-semibold tracking-tight text-maestro-navy">{currentValue}</p>
          <p className="mt-1 text-xs text-slate-500">{definitions[selected].unit}</p>
          <p className="mt-4 text-sm text-slate-600">{trend?.available ? trend.text : 'Comparação indisponível para estes períodos.'}</p>
          {comparable && current && prior && current.valor !== null && prior.valor !== null && <div className="mt-7 space-y-4" role="img" aria-label={`${definitions[selected].name}: período atual ${currentValue}; anterior ${display(selected, prior)}`}>
            <div><div className="flex justify-between text-xs text-slate-500"><span>Período escolhido</span><strong className="text-maestro-navy">{currentValue}</strong></div><div className="mt-2 h-3 rounded-full bg-slate-100"><div className="h-3 rounded-full" style={{ width: barWidth(current.valor, maximum), backgroundColor: chosenGroup.color }}/></div></div>
            <div><div className="flex justify-between text-xs text-slate-500"><span>Período anterior</span><strong className="text-maestro-navy">{display(selected, prior)}</strong></div><div className="mt-2 h-3 rounded-full bg-slate-100"><div className="h-3 rounded-full opacity-50" style={{ width: barWidth(prior.valor, maximum), backgroundColor: chosenGroup.color }}/></div></div>
          </div>}
          <button type="button" aria-expanded={showMeaning} onClick={() => setShowMeaning(!showMeaning)} className="mt-7 inline-flex items-center gap-1 text-xs font-semibold text-maestro-teal"><Info size={15}/> Entender indicador</button>
          {showMeaning && <p className="mt-3 text-xs leading-5 text-slate-600">{definitions[selected].meaning} {current?.cobertura.observacao ?? ''}</p>}
        </section>
        <aside className="rounded-2xl bg-white p-5"><p className="text-xs font-semibold uppercase tracking-widest text-slate-500">Nesta área</p><div className="mt-4 space-y-1">{chosenGroup.ids.map((id) => <button type="button" key={id} aria-pressed={selected === id} onClick={() => setSelected(id)} className={`flex w-full items-center justify-between gap-3 rounded-lg px-3 py-3 text-left text-sm ${selected === id ? 'bg-emerald-50 text-maestro-navy' : 'text-slate-600 hover:bg-slate-50'}`}><span>{definitions[id].name}</span><strong className="whitespace-nowrap text-xs tabular-nums">{display(id, data.metrics.find((item) => item.metricId === id)?.atual ?? null)}</strong></button>)}</div></aside>
      </div>
      {decision && (
        <section className="mt-5 rounded-2xl bg-[#dce9bd] px-5 py-4 text-maestro-navy" aria-labelledby="metric-decision">
          <h3 id="metric-decision" className="flex items-center gap-2 text-sm font-semibold">
            <Lightbulb size={16} aria-hidden="true" /> {decision.title}
          </h3>
          <p className="mt-2 text-sm leading-6">{decision.action}</p>
        </section>
      )}
    </> : null}
  </section></AppShell>;
}
