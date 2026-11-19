import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowDownRight, ArrowRight, ArrowUpRight, CalendarRange, ChevronDown, HeartHandshake, Layers3, ShieldAlert, UsersRound } from 'lucide-react';
import { AiUsageProfilePanel } from '../../components/analytics/AiUsageProfilePanel';
import { AppShell } from '../../components/layout/AppShell';
import { dashboardFailure, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { getManagerDashboard, type DashboardData, type DashboardPeriod } from '../../services/dashboards';
import { getManagerRanking, type DepartmentRanking } from '../../services/ranking';
import { rankingDisplayScore } from '../../components/analytics/rankingDisplayScore';
import { useAuthStore } from '../../store/authStore';

const periods: { value: DashboardPeriod; label: string }[] = [
  { value: 'MONTHLY', label: 'Mês escolhido' },
  { value: 'BIMONTHLY', label: '2 meses até o escolhido' },
  { value: 'QUARTERLY', label: '3 meses até o escolhido' },
  { value: 'SEMESTERLY', label: '6 meses até o escolhido' },
];
const format = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });
const integer = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 0 });

function metric(data: DashboardData, id: string, previous = false) {
  const entry = data.metrics.find((item) => item.metricId === id);
  const value = previous ? entry?.anterior : entry?.atual;
  return value?.status === 'CONCLUSIVO' ? value.valor : null;
}
function tokens(data: DashboardData, previous = false) {
  const calls = metric(data, 'MET-01', previous);
  const average = metric(data, 'MET-03', previous);
  return calls === null || average === null ? null : calls * average;
}
function comparison(data: DashboardData, current: number | null, previous: number | null, unit: '%' | 'tokens' | 'events' | 'score') {
  if (current === null || previous === null || data.formulaVersion !== data.previousFormulaVersion) {
    return { text: 'Sem comparação conclusiva', direction: 'same' as const };
  }
  const delta = current - previous;
  if (Math.abs(delta) < 0.05) return { text: 'Sem mudança em relação ao período anterior', direction: 'same' as const };
  const amount = unit === 'tokens' ? integer.format(Math.abs(delta)) : format.format(Math.abs(delta));
  const suffix = unit === '%' ? Math.abs(delta) === 1 ? ' ponto percentual' : ' pontos percentuais' : unit === 'tokens' ? ' tokens'
    : unit === 'events' ? ' eventos/10 mil chamadas' : ' ponto(s)';
  return { text: `${delta > 0 ? '+' : '−'}${amount}${suffix} em relação ao período anterior`, direction: delta > 0 ? 'up' as const : 'down' as const };
}

function TeamIndicators({ data }: { data: DashboardData }) {
  const entries = [
    { title: 'Adoção de IA', icon: UsersRound, value: metric(data, 'MET-02'), previous: metric(data, 'MET-02', true), unit: '%' as const, note: 'Colaboradores ativos hoje com uso no período' },
    { title: 'Tokens estimados', icon: Layers3, value: tokens(data), previous: tokens(data, true), unit: 'tokens' as const, note: 'Total calculado a partir das chamadas e tokens por chamada' },
    { title: 'Chamadas fora das regras de uso', icon: ShieldAlert, value: metric(data, 'MET-09'), previous: metric(data, 'MET-09', true), unit: '%' as const, note: 'Parcela das chamadas classificadas fora das regras de uso' },
  ];
  const display = (value: number | null, unit: '%' | 'tokens') => value === null
    ? 'Inconclusivo' : `${unit === 'tokens' ? integer.format(value) : format.format(value)}${unit === '%' ? '%' : ''}`;
  return <>
    <div className="mt-5 flex items-center gap-2 text-xs text-slate-500"><CalendarRange size={16} className="text-maestro-teal" aria-hidden="true"/><span>{data.currentPeriod.label} · comparação automática com o período anterior</span></div>
    <section aria-label="Indicadores da equipe" className="mt-3 grid gap-px overflow-hidden rounded-2xl bg-[#32605a] sm:grid-cols-3">
    {entries.map((item) => {
      const change = comparison(data, item.value, item.previous, item.unit);
      const ChangeIcon = change.direction === 'up' ? ArrowUpRight : change.direction === 'down' ? ArrowDownRight : ArrowRight;
      const Icon = item.icon;
      return <article key={item.title} className="bg-[#003b37] p-5 text-white sm:p-6">
        <h2 className="flex items-center gap-2 text-sm text-white/75"><Icon size={17} className="shrink-0 text-maestro-yellow" aria-hidden="true" />{item.title}</h2>
        <p className="mt-3 font-poppins text-3xl font-semibold tracking-tight tabular-nums">{display(item.value, item.unit)}</p>
        <p className="mt-2 flex items-start gap-1.5 text-xs text-[#d6e2b9]"><ChangeIcon size={14} className="mt-0.5 shrink-0" aria-hidden="true"/><span>{change.text}</span></p>
        <p className="mt-2 text-xs text-white/60">{item.note}</p>
      </article>;
    })}
    </section>
  </>;
}

function DepartmentMetricCards({ data }: { data: DashboardData }) {
  const entries = [
    { id: 'MET-10', title: 'Alertas de segurança', description: 'Taxa de eventos por 10.000 chamadas.', Icon: ShieldAlert },
    { id: 'MET-11', title: 'Utilidade das respostas', description: 'Média das avaliações feitas pela equipe.', Icon: HeartHandshake },
  ] as const;
  return <section aria-labelledby="department-metrics" className="mt-8">
    <h2 id="department-metrics" className="font-poppins text-xl font-semibold text-maestro-navy">Segurança e utilidade</h2>
    <div className="mt-3 grid gap-3 md:grid-cols-2">{entries.map(({ id, title, description, Icon }) => {
      const entry = data.metrics.find((item) => item.metricId === id);
      const current = entry?.atual;
      const currentValue = current?.status === 'CONCLUSIVO' ? current.valor : null;
      const available = currentValue !== null;
      const value = !available ? 'Inconclusivo' : id === 'MET-11'
        ? `${format.format(currentValue)} / 5`
        : format.format(currentValue);
      const trend = entry ? comparison(data, metric(data, id), metric(data, id, true), id === 'MET-11' ? 'score' : 'events') : null;
      const TrendIcon = trend?.direction === 'up' ? ArrowUpRight : trend?.direction === 'down' ? ArrowDownRight : ArrowRight;
      const coverage = current?.cobertura;
      const detail = id === 'MET-11'
        ? coverage && coverage.percentual !== null
          ? `${integer.format(coverage.comDadosObrigatorios)} avaliações · ${format.format(coverage.percentual)}% de cobertura`
          : 'O resultado exige pelo menos 10 avaliações e 20% de cobertura.'
        : metric(data, 'MET-01') === 0
          ? 'Sem chamadas suficientes para calcular a taxa neste período.'
          : coverage?.completa === false
            ? 'Parte dos eventos não pôde ser associada ao departamento.'
            : 'Eventos identificados no período; não representam necessariamente incidentes.';
      return <article key={id} className="rounded-2xl bg-white p-5 sm:p-6">
        <div className="flex items-start gap-3"><span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl bg-maestro-teal/10 text-maestro-teal"><Icon size={19} aria-hidden="true"/></span><div><h3 className="font-semibold text-maestro-navy">{title}</h3><p className="mt-1 text-xs text-slate-500">{description}</p></div></div>
        <p className={`mt-5 font-poppins text-2xl font-semibold tracking-tight ${available ? 'text-maestro-navy' : 'text-slate-400'}`}>{value}</p>
        {id === 'MET-10' && available && <p className="text-xs text-slate-500">eventos por 10.000 chamadas</p>}
        <p className="mt-2 flex items-start gap-1.5 text-xs text-slate-600"><TrendIcon size={14} className="mt-0.5 shrink-0 text-maestro-teal" aria-hidden="true"/><span>{trend?.text ?? 'Sem comparação conclusiva'}</span></p>
        <p className="mt-3 border-t border-slate-100 pt-3 text-xs leading-5 text-slate-500">{detail}</p>
      </article>;
    })}</div>
  </section>;
}

function TeamRanking({ period, referenceMonth }: { period: DashboardPeriod; referenceMonth?: string }) {
  const [ranking, setRanking] = useState<DepartmentRanking | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [criteriaOpen, setCriteriaOpen] = useState(false);
  useEffect(() => {
    const controller = new AbortController();
    setLoading(true); setError(false); setRanking(null);
    getManagerRanking(period, controller.signal, referenceMonth).then((result) => { if (!controller.signal.aborted) setRanking(result); })
      .catch(() => { if (!controller.signal.aborted) setError(true); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [period, referenceMonth]);
  const top = ranking?.colaboradores.filter((person) => person.dentroDoTop && person.estadoDados === 'ELEGIVEL') ?? [];
  return <section aria-labelledby="team-ranking" className="mt-8 overflow-hidden rounded-2xl bg-white p-5 sm:p-6">
    <header className="flex items-center justify-between gap-5">
      <div><p className="text-[11px] font-semibold uppercase tracking-[0.16em] text-maestro-teal">Reconhecimento da equipe</p>
        <h2 id="team-ranking" className="mt-1 font-poppins text-xl font-semibold text-maestro-navy">Colaboradores em destaque</h2>
        <p className="mt-1 text-xs text-slate-500">Ranking da equipe no período selecionado</p></div>
      <div className="relative mr-1 flex h-[92px] w-[92px] shrink-0 items-center justify-center rounded-full bg-[#f3f1e8] sm:mr-3 sm:h-[112px] sm:w-[112px]">
        <span aria-hidden="true" className="absolute -right-1 top-1 h-3 w-3 rounded-full bg-[#ffbc11]"/>
        <img src="/mascote-batuta-trophy.png" alt="" aria-hidden="true" className="relative z-10 h-[86px] w-[86px] object-contain sm:h-[108px] sm:w-[108px]"/>
      </div>
    </header>
    {loading ? <p role="status" className="mt-6 text-sm text-slate-500">Carregando ranking…</p> : error ? <p role="alert" className="mt-6 text-sm text-rose-700">Não foi possível carregar o ranking.</p> : top.length && ranking ? <><p className="mt-4 text-right text-xs text-slate-500">Índice relativo · 0 a 100</p><ol className="mt-2 divide-y divide-slate-100">{top.map((person) => <li key={person.funcionarioId} className="flex items-center gap-3 py-3"><span className="w-7 text-sm text-slate-400">{String(person.posicao).padStart(2, '0')}</span><span className="min-w-0 flex-1 truncate text-sm font-medium text-maestro-navy">{person.nome ?? person.funcionarioId}</span><strong className="text-sm tabular-nums text-maestro-navy">{rankingDisplayScore(ranking, person.pontuacaoFinal) ?? '—'}</strong></li>)}</ol><p className="mt-2 text-xs text-slate-500">Escala relativa ao departamento e período; não mede produtividade. “—” indica pontuações iguais.</p></> : <p className="mt-6 text-sm text-slate-500">Sem colaboradores elegíveis neste período.</p>}
    <button type="button" aria-expanded={criteriaOpen} onClick={() => setCriteriaOpen(!criteriaOpen)} className="mt-5 inline-flex items-center gap-1 text-xs font-semibold text-maestro-teal">Entender os critérios <ChevronDown size={14} aria-hidden="true"/></button>
    {criteriaOpen && <p className="mt-2 max-w-2xl text-xs leading-5 text-slate-600">A pontuação compara tokens por chamada, sucesso técnico e chamadas fora das regras de uso, com os pesos definidos pela empresa. Pessoas com dados insuficientes não recebem posição. A pontuação é relativa e não mede produtividade.</p>}
  </section>;
}

export function ManagerDashboard() {
  const user = useAuthStore((state) => state.user);
  const [period, setPeriod] = useState<DashboardPeriod>('MONTHLY');
  const [referenceMonth, setReferenceMonth] = useState('');
  const previous = new Date(); previous.setDate(1); previous.setMonth(previous.getMonth() - 1);
  const lastCompleteMonth = `${previous.getFullYear()}-${String(previous.getMonth() + 1).padStart(2, '0')}`;
  const { dashboard, loading, error, retry } = useDashboardQuery(getManagerDashboard, { period, ...(referenceMonth ? { referenceMonth } : {}) });
  const failure = error ? dashboardFailure(error) : null;
  if (!user) return null;
  return <AppShell user={user}><main className="mx-auto max-w-[1120px] pb-10">
    <header className="flex flex-wrap items-end justify-between gap-5"><div><p className="text-sm font-semibold text-maestro-teal">{user.department?.name ? `O departamento ${user.department.name} em perspectiva` : 'Seu departamento em perspectiva'}</p><h1 className="mt-2 font-poppins text-4xl font-semibold tracking-tight text-maestro-navy">Olá, {user.name.split(' ')[0]}</h1><p className="mt-2 text-sm text-slate-600">Os indicadores abaixo representam o departamento, incluindo seu uso. Seus dados individuais estão em <Link to="/gestor/meu-uso" className="font-semibold text-maestro-teal underline underline-offset-4 hover:text-maestro-navy">Meu uso</Link>.</p></div><div className="flex flex-wrap gap-3"><label className="text-xs text-slate-500">Mês de referência<input aria-label="Mês de referência" type="month" max={lastCompleteMonth} value={referenceMonth || lastCompleteMonth} onChange={(event) => setReferenceMonth(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"/></label><label className="text-xs text-slate-500">Período<select aria-label="Período" value={period} onChange={(event) => setPeriod(event.target.value as DashboardPeriod)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy">{periods.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}</select></label></div></header>
    {loading && <p role="status" className="mt-7 rounded-2xl bg-white p-6 text-sm">Carregando indicadores…</p>}
    {!loading && failure && <div role="alert" className="mt-7 rounded-2xl bg-white p-6 text-sm"><p>{failure.message}</p>{failure.retry && <button type="button" onClick={() => void retry()} className="mt-3 font-semibold text-maestro-teal underline">Tentar novamente</button>}</div>}
    {!loading && !failure && dashboard && <><TeamIndicators data={dashboard}/><DepartmentMetricCards data={dashboard}/></>}
    <TeamRanking period={period} referenceMonth={referenceMonth || undefined}/>
    {user.company?.id && <AiUsageProfilePanel key={user.id} mode="manager" companyId={user.company.id} />}
  </main></AppShell>;
}
