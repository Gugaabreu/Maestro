import { useEffect, useState } from 'react';
import { ArrowRight, ChevronDown } from 'lucide-react';
import { Link } from 'react-router-dom';
import { dashboardFailure, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { listAlerts, type FinOpsAlert } from '../../services/alerts';
import { listDepartments, type DepartmentRecord } from '../../services/departments';
import { getAdminDashboard, type DashboardData, type DashboardPeriod } from '../../services/dashboards';
import { getCompanyAdminRanking, type DepartmentRanking } from '../../services/ranking';

const indicators = [
  { id: 'MET-02', title: 'Adoção de IA', note: 'Colaboradores ativos com uso no período' },
  { id: 'MET-07', title: 'Orçamento consumido', note: 'Do orçamento cadastrado para o período' },
  { id: 'MET-09', title: 'Uso fora da política', note: 'Chamadas classificadas fora da política' },
] as const;
function value(data: DashboardData, id: string) {
  const item = data.metrics.find((metric) => metric.metricId === id)?.atual;
  return item?.status === 'CONCLUSIVO' && item.valor !== null
    ? `${new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 }).format(item.valor)}%` : 'Inconclusivo';
}

export function AdminHomeOverview({ period, onPeriodChange }: { period: DashboardPeriod; onPeriodChange: (period: DashboardPeriod) => void }) {
  const [referenceMonth, setReferenceMonth] = useState('');
  const now = new Date();
  const previousMonth = new Date(now.getFullYear(), now.getMonth() - 1, 1);
  const lastCompleteMonth = `${previousMonth.getFullYear()}-${String(previousMonth.getMonth() + 1).padStart(2, '0')}`;
  const { dashboard, error, loading, retry } = useDashboardQuery(getAdminDashboard, { period, ...(referenceMonth ? { referenceMonth } : {}) });
  const [alert, setAlert] = useState<FinOpsAlert | null>(null);
  const [alertError, setAlertError] = useState(false);
  const [departments, setDepartments] = useState<DepartmentRecord[]>([]);
  const [departmentId, setDepartmentId] = useState('');
  const [ranking, setRanking] = useState<DepartmentRanking | null>(null);
  const [rankingError, setRankingError] = useState(false);
  const [expanded, setExpanded] = useState(false);
  const [criteriaOpen, setCriteriaOpen] = useState(false);
  const failure = error ? dashboardFailure(error) : null;

  useEffect(() => {
    const controller = new AbortController();
    async function loadDepartments() {
      const active: DepartmentRecord[] = [];
      let page = 0;
      let totalPages = 1;
      while (page < totalPages) {
        const result = await listDepartments({ pagina: page, tamanho: 100, ordenarPor: 'nome', crescente: true }, controller.signal);
        active.push(...result.itens.filter((item) => item.ativo));
        totalPages = result.totalPaginas;
        page += 1;
      }
      if (!controller.signal.aborted) { setDepartments(active); setDepartmentId(active[0]?.id ?? ''); }
    }
    void loadDepartments()
      .catch(() => { if (!controller.signal.aborted) setRankingError(true); });
    return () => controller.abort();
  }, []);
  useEffect(() => {
    if (!departmentId) return;
    const controller = new AbortController(); setRanking(null); setRankingError(false);
    getCompanyAdminRanking(period, departmentId, controller.signal, referenceMonth || undefined)
      .then((result) => { if (!controller.signal.aborted) setRanking(result); })
      .catch(() => { if (!controller.signal.aborted) setRankingError(true); });
    return () => controller.abort();
  }, [period, departmentId, referenceMonth]);
  useEffect(() => {
    if (!dashboard) return;
    const controller = new AbortController();
    const start = dashboard.currentPeriod.from.slice(0, 7);
    const end = new Date(new Date(dashboard.currentPeriod.to).getTime() - 86_400_000).toISOString().slice(0, 7);
    setAlert(null); setAlertError(false);
    listAlerts({ status: 'ATIVO', categorias: ['ORCAMENTO'], periodoInicio: start, periodoFim: end, tamanho: 1 }, controller.signal)
      .then((result) => { if (!controller.signal.aborted) setAlert(result.itens[0] ?? null); })
      .catch(() => { if (!controller.signal.aborted) setAlertError(true); });
    return () => controller.abort();
  }, [dashboard]);

  const top = ranking?.colaboradores.filter((person) => person.dentroDoTop && person.estadoDados === 'ELEGIVEL') ?? [];
  const noUsage = dashboard?.metrics.find((item) => item.metricId === 'MET-01')?.atual?.valor === 0;
  return <section className="mx-auto max-w-[1120px] pb-10">
    <header className="flex flex-wrap items-center justify-between gap-4"><div><p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-maestro-teal">Visão da empresa</p><h1 className="mt-3 font-poppins text-4xl font-semibold tracking-tight text-maestro-navy">Seu próximo passo.</h1></div><div className="flex flex-wrap gap-3"><label className="text-xs text-slate-500">Mês de referência<input aria-label="Mês de referência" type="month" max={lastCompleteMonth} value={referenceMonth || lastCompleteMonth} onChange={(event) => setReferenceMonth(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"/></label><label className="text-xs text-slate-500">Período<select aria-label="Período da página inicial" value={period} onChange={(event) => onPeriodChange(event.target.value as DashboardPeriod)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="MONTHLY">Mês escolhido</option><option value="BIMONTHLY">2 meses até o escolhido</option><option value="QUARTERLY">3 meses até o escolhido</option><option value="SEMESTERLY">6 meses até o escolhido</option></select></label></div></header>

    <div className="mt-6 grid min-h-40 grid-cols-[64px_1fr] items-center gap-4 rounded-2xl bg-[#dce9bd] p-5 text-maestro-navy sm:grid-cols-[92px_1fr] sm:p-6"><div aria-hidden="true" className="relative h-24 w-16 rotate-[-7deg] rounded-[22px] bg-maestro-teal sm:w-20"><span className="absolute left-4 top-8 h-3 w-1.5 rounded-full bg-white sm:left-6"/><span className="absolute left-8 top-8 h-3 w-1.5 rounded-full bg-white sm:left-10"/><span className="absolute -right-2 top-2 h-12 w-1 rotate-[22deg] rounded-full bg-[#ff6b3e]"/></div><div><p className="text-[11px] font-semibold uppercase tracking-widest text-maestro-teal">Ponto de atenção</p><h2 className="mt-2 font-poppins text-xl font-semibold tracking-tight">{alert ? alert.titulo : 'Acompanhe os sinais da empresa.'}</h2><p className="mt-1 text-sm text-maestro-navy/75">{alert ? 'Há um alerta de orçamento ativo neste período.' : alertError ? 'Alertas financeiros indisponíveis.' : 'Nenhum alerta de orçamento ativo neste período.'}</p>{alert && <Link className="mt-4 inline-flex items-center gap-2 rounded-lg bg-maestro-navy px-4 py-2.5 text-xs font-semibold text-white" to="/admin/alertas-finops">Ver alerta <ArrowRight size={15}/></Link>}</div></div>

    <h2 className="mt-8 font-poppins text-sm font-semibold text-maestro-navy">A empresa em três números</h2><div className="mt-3 rounded-2xl bg-maestro-navy p-5 text-white sm:p-6">{loading ? <p role="status">Carregando indicadores…</p> : failure ? <div role="alert"><p>{failure.message}</p>{failure.retry && <button type="button" onClick={() => void retry()} className="mt-2 underline">Tentar novamente</button>}</div> : dashboard ? <><p className="text-xs text-emerald-100">{dashboard.currentPeriod.label} · empresa inteira</p>{noUsage ? <p role="status" className="mt-5 text-lg">Sem registros de uso neste período. Escolha outro mês para analisar.</p> : <div className="mt-5 grid gap-6 md:grid-cols-3">{indicators.map((item) => <article key={item.id} data-metric-id={item.id} className="border-b border-white/20 pb-4 last:border-0 last:pb-0 md:border-b-0 md:border-r md:pb-0 md:pr-5 md:last:border-r-0"><h3 className="text-xs text-emerald-100">{item.title}</h3><p className="mt-1 font-poppins text-4xl font-semibold tracking-tight">{value(dashboard, item.id)}</p><p className="mt-2 text-xs leading-5 text-emerald-100/80">{item.note}</p></article>)}</div>}</> : null}</div>

    <div className="mt-8 flex items-center justify-between"><h2 className="font-poppins text-sm font-semibold text-maestro-navy">Um olhar para as pessoas</h2><span className="text-[11px] uppercase tracking-widest text-slate-500">Dentro de cada área</span></div><section aria-labelledby="home-ranking" className="mt-3 rounded-2xl bg-white p-5 sm:p-6"><div className="flex flex-wrap items-end justify-between gap-3"><div><h3 id="home-ranking" className="font-poppins text-lg font-semibold text-maestro-navy">Ranking de colaboradores</h3><p className="mt-1 text-xs text-slate-500">Mesma área, mesmo período, mesmos critérios.</p></div><label className="text-xs text-slate-500">Departamento<select aria-label="Departamento do ranking" value={departmentId} onChange={(event) => { setDepartmentId(event.target.value); setExpanded(false); }} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"><option value="">Selecione uma área</option>{departments.map((department) => <option key={department.id} value={department.id}>{department.nome}</option>)}</select></label></div><div className="mt-6 flex justify-between border-b border-slate-100 pb-2 text-[11px] uppercase tracking-wider text-slate-400"><span>Colaborador</span><span>Pontuação</span></div>
      {rankingError ? <p role="alert" className="py-5 text-sm text-rose-700">Não foi possível carregar o ranking.</p> : !departmentId ? <p className="py-5 text-sm text-slate-500">Selecione uma área para ver o ranking.</p> : !ranking ? <p role="status" className="py-5 text-sm text-slate-500">Carregando ranking…</p> : top.length ? <ol>{(expanded ? top : top.slice(0, 3)).map((person) => <li key={person.funcionarioId} className="flex items-center gap-3 border-b border-slate-100 py-3"><span className="w-6 text-lg text-slate-400">{String(person.posicao).padStart(2, '0')}</span><span className="flex h-9 w-9 items-center justify-center rounded-full bg-emerald-50 text-xs font-semibold text-maestro-teal">{(person.nome ?? person.funcionarioId).split(' ').map((part) => part[0]).slice(0, 2).join('')}</span><span className="min-w-0 flex-1 truncate text-sm text-maestro-navy">{person.nome ?? person.funcionarioId}</span><strong className="font-poppins text-sm tabular-nums text-maestro-navy">{person.pontuacaoFinal?.toFixed(2)}</strong></li>)}</ol> : <p className="py-5 text-sm text-slate-500">Sem colaboradores elegíveis neste período.</p>}
      <div className="mt-4 flex flex-wrap items-center justify-between gap-3"><span className="text-xs text-slate-500">Pontuação relativa; não mede produtividade.</span>{top.length > 3 && <button type="button" onClick={() => setExpanded(!expanded)} className="inline-flex items-center gap-1 text-xs font-semibold text-maestro-teal">{expanded ? 'Mostrar menos' : 'Ver ranking completo'} <ArrowRight size={14}/></button>}</div><button type="button" aria-expanded={criteriaOpen} onClick={() => setCriteriaOpen(!criteriaOpen)} className="mt-3 inline-flex items-center gap-1 text-xs text-maestro-teal">Entender os critérios <ChevronDown size={14}/></button>{criteriaOpen && <p className="mt-2 text-xs leading-5 text-slate-600">Tokens por chamada, sucesso técnico e uso fora da política, com os pesos configurados pela empresa. Pessoas com dados insuficientes não recebem posição.</p>}</section>
  </section>;
}
