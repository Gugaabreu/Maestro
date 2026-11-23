import { useEffect, useState, type ReactNode } from 'react';
import { ArrowRight, ChevronDown, Gauge, ShieldAlert, UsersRound } from 'lucide-react';
import { Link } from 'react-router-dom';
import { dashboardFailure, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { getAdminDashboard, type DashboardData, type DashboardPeriod } from '../../services/dashboards';
import { getCompanyAdminRanking, type DepartmentRanking } from '../../services/ranking';
import { getPeopleCatalogs } from '../../services/people';
import { rankingDisplayScore } from './rankingDisplayScore';
import { AiUsageProfilePanel } from './AiUsageProfilePanel';
import { dashboardPeriodFor, useAnalysisFilters } from '../../store/analysisFilters';

const indicators = [
  { id: 'MET-02', title: 'Adoção de IA', icon: UsersRound, note: 'Colaboradores ativos com uso no período' },
  { id: 'MET-07', title: 'Orçamento consumido', icon: Gauge, note: 'Da empresa inteira no período' },
  { id: 'MET-09', title: 'Chamadas fora das regras de uso', icon: ShieldAlert, note: 'Chamadas classificadas fora das regras de uso' },
] as const;
function value(data: DashboardData, id: string) {
  const item = data.metrics.find((metric) => metric.metricId === id)?.atual;
  return item?.status === 'CONCLUSIVO' && item.valor !== null
    ? `${new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 }).format(item.valor)}%` : 'Inconclusivo';
}

export function AdminHomeOverview({ companyId, aprendizado }: { companyId: string; aprendizado?: ReactNode }) {
  const referenceMonth = useAnalysisFilters(state => state.referenceMonth);
  const months = useAnalysisFilters(state => state.months);
  const departmentId = useAnalysisFilters(state => state.departmentId);
  const period: DashboardPeriod = dashboardPeriodFor(months);
  const companyQuery = useDashboardQuery(getAdminDashboard, { period, referenceMonth });
  const departmentQuery = useDashboardQuery(getAdminDashboard, { period, referenceMonth, departmentId }, Boolean(departmentId));
  const { dashboard, error, loading, retry } = departmentId ? departmentQuery : companyQuery;
  const [ranking, setRanking] = useState<DepartmentRanking | null>(null);
  const [rankingError, setRankingError] = useState(false);
  const [expanded, setExpanded] = useState(false);
  const [criteriaOpen, setCriteriaOpen] = useState(false);
  const [departmentNames, setDepartmentNames] = useState<Record<string, string>>({});
  const failure = error ? dashboardFailure(error) : null;

  useEffect(() => {
    if (!companyId || !departmentId) return;
    const controller = new AbortController();
    getPeopleCatalogs(controller.signal, companyId)
      .then(catalogs => {
        if (!controller.signal.aborted) {
          setDepartmentNames(Object.fromEntries(catalogs.departamentos.map(item => [item.id, item.nome])));
        }
      })
      .catch(() => { if (!controller.signal.aborted) setDepartmentNames({}); });
    return () => controller.abort();
  }, [companyId, departmentId]);

  useEffect(() => {
    if (!departmentId) return;
    const controller = new AbortController(); setRanking(null); setRankingError(false);
    getCompanyAdminRanking(period, departmentId, controller.signal, referenceMonth || undefined)
      .then((result) => { if (!controller.signal.aborted) setRanking(result); })
      .catch(() => { if (!controller.signal.aborted) setRankingError(true); });
    return () => controller.abort();
  }, [period, departmentId, referenceMonth]);

  const top = ranking?.colaboradores.filter((person) => person.dentroDoTop && person.estadoDados === 'ELEGIVEL') ?? [];
  const noUsage = dashboard?.metrics.find((item) => item.metricId === 'MET-01')?.atual?.valor === 0;
  return <section className="mx-auto max-w-[1120px] pb-10">
    <div className="flex flex-wrap items-center justify-between gap-x-6 gap-y-3">
      <header><p className="text-[11px] font-semibold uppercase tracking-[0.18em] text-maestro-teal">Visão da empresa</p><h1 className="mt-3 font-poppins text-4xl font-semibold tracking-tight text-maestro-navy">Seu próximo passo.</h1></header>
      {aprendizado && <div className="ml-auto">{aprendizado}</div>}
    </div>
    <div className="mt-6 grid min-h-40 grid-cols-[76px_1fr] items-center gap-4 rounded-2xl bg-[#dce9bd] p-5 text-maestro-navy sm:grid-cols-[112px_1fr] sm:p-6"><img src="/maestro-mascote.png" alt="" aria-hidden="true" className="h-24 w-[76px] object-contain sm:h-28 sm:w-28"/><div><p className="text-[11px] font-semibold uppercase tracking-widest text-maestro-teal">Tarefas recorrentes</p><h2 className="mt-2 font-poppins text-xl font-semibold tracking-tight">Veja o que sua equipe faz repetidamente com IA.</h2><p className="mt-1 text-sm text-maestro-navy/75">O agente identifica padrões nas chamadas e apresenta oportunidades de padronização para sua avaliação.</p><Link className="mt-4 inline-flex items-center gap-2 rounded-lg bg-maestro-navy px-4 py-2.5 text-xs font-semibold text-white" to="/admin/oportunidades-processos">Ver oportunidades <ArrowRight size={15}/></Link></div></div>

    <h2 className="mt-8 font-poppins text-sm font-semibold text-maestro-navy">A empresa em três números</h2><div className="mt-3 rounded-2xl bg-maestro-navy p-5 text-white sm:p-6">{loading ? <p role="status">Carregando indicadores…</p> : failure ? <div role="alert"><p>{failure.message}</p>{failure.retry && <button type="button" onClick={() => void retry()} className="mt-2 underline">Tentar novamente</button>}</div> : dashboard ? <><p className="text-xs text-emerald-100">{dashboard.currentPeriod.label} · {departmentId ? (departmentNames[departmentId] ?? 'departamento selecionado') : 'empresa inteira'}</p>{noUsage ? <p role="status" className="mt-5 text-lg">Sem registros de uso neste período. Escolha outro mês para analisar.</p> : <div className="mt-5 grid gap-6 md:grid-cols-3">{indicators.map((item) => <article key={item.id} data-metric-id={item.id} className="border-b border-white/20 pb-4 last:border-0 last:pb-0 md:border-b-0 md:border-r md:pb-0 md:pr-5 md:last:border-r-0"><h3 className="flex items-center gap-2 text-xs text-emerald-100"><item.icon size={17} className="shrink-0 text-maestro-yellow" aria-hidden="true" />{item.title}</h3><p className="mt-1 font-poppins text-4xl font-semibold tracking-tight">{value(item.id === 'MET-07' ? (companyQuery.dashboard ?? dashboard) : dashboard, item.id)}</p><p className="mt-2 text-xs leading-5 text-emerald-100/80">{item.note}</p></article>)}</div>}</> : null}</div>

    <div className="mt-8 flex items-center justify-between"><h2 className="font-poppins text-sm font-semibold text-maestro-navy">Um olhar para as pessoas</h2><span className="text-[11px] uppercase tracking-widest text-slate-500">Dentro de cada área</span></div><div className={`mt-3 grid items-stretch gap-4 ${companyId === 'C01' ? 'xl:grid-cols-2' : ''}`}><section aria-labelledby="home-ranking" className="flex h-full min-w-0 flex-col rounded-2xl bg-[#dce8cc] p-5 text-maestro-navy shadow-sm sm:p-6"><header className="flex items-start justify-between gap-2"><div><p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-maestro-teal">Reconhecimento da área</p><h3 id="home-ranking" className="mt-1 font-poppins text-xl font-semibold text-maestro-navy">Colaboradores em destaque</h3><p className="mt-1 text-xs text-[#4e675d]">Destaques da área selecionada no período</p></div><div className="flex h-[86px] w-[86px] shrink-0 items-center justify-center rounded-full bg-[#c3dbaa]"><img src="/mascote-batuta-trophy.png" alt="" aria-hidden="true" className="h-[86px] w-[86px] object-contain"/></div></header>{ranking && <p className="mt-3 text-xs text-[#4e675d]">{ranking.colaboradores.filter(person => person.estadoDados === 'ELEGIVEL').length} de {ranking.colaboradores.length} colaboradores considerados têm dados completos neste período.</p>}<p className="mt-4 text-right text-xs text-[#4e675d]">Índice relativo · 0 a 100</p>
      {rankingError ? <p role="alert" className="py-5 text-sm text-rose-700">Não foi possível carregar o ranking.</p> : !departmentId ? <p className="py-5 text-sm text-[#4e675d]">Selecione uma área para ver o ranking.</p> : !ranking ? <p role="status" className="py-5 text-sm text-[#4e675d]">Carregando ranking…</p> : top.length ? <ol className="mt-2 grid gap-2">{(expanded ? top : top.slice(0, 3)).map((person) => <li key={person.funcionarioId} className="flex min-w-0 items-center gap-3 rounded-xl bg-white/90 px-3 py-3 shadow-sm"><span className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-lg text-xs font-semibold ${person.posicao === 1 ? 'bg-maestro-yellow text-maestro-navy' : 'bg-[#e7eee0] text-[#4e675d]'}`}>{String(person.posicao).padStart(2, '0')}</span><span className="min-w-0 flex-1 truncate text-sm font-medium text-maestro-navy">{person.nome ?? person.funcionarioId}</span><strong className="shrink-0 text-sm tabular-nums text-maestro-navy">{rankingDisplayScore(ranking, person.pontuacaoFinal) ?? '—'}</strong></li>)}</ol> : <p className="py-5 text-sm text-[#4e675d]">Sem colaboradores elegíveis neste período.</p>}
      <div className="mt-4 flex flex-wrap items-center justify-between gap-3"><span className="text-xs text-slate-500">Escala relativa ao departamento e período; não mede produtividade. “—” indica pontuações iguais.</span>{top.length > 3 && <button type="button" onClick={() => setExpanded(!expanded)} className="inline-flex items-center gap-1 text-xs font-semibold text-maestro-teal">{expanded ? 'Mostrar menos' : 'Ver ranking completo'} <ArrowRight size={14}/></button>}</div><button type="button" aria-expanded={criteriaOpen} onClick={() => setCriteriaOpen(!criteriaOpen)} className="mt-3 inline-flex items-center gap-1 text-xs text-maestro-teal">Entender os critérios <ChevronDown size={14}/></button>{criteriaOpen && <p className="mt-2 text-xs leading-5 text-slate-600">Tokens por chamada, sucesso técnico e chamadas fora das regras de uso, com os pesos configurados pela empresa. Pessoas com dados insuficientes não recebem posição.</p>}</section>
      {companyId && <AiUsageProfilePanel mode="company-admin" companyId={companyId} darkCard />}
    </div>
  </section>;
}
