import { useEffect, useState } from 'react';
import { ChevronDown } from 'lucide-react';
import { AppShell } from '../../components/layout/AppShell';
import { dashboardFailure, useDashboardQuery } from '../../hooks/useDashboardQuery';
import { getManagerDashboard, type DashboardData, type DashboardPeriod } from '../../services/dashboards';
import { getManagerRanking, type DepartmentRanking } from '../../services/ranking';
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
function comparison(current: number | null, previous: number | null, unit: string) {
  if (current === null || previous === null) return 'Comparação indisponível';
  const delta = current - previous;
  if (Math.abs(delta) < 0.05) return 'Sem mudança em relação ao período anterior';
  return `${delta > 0 ? '+' : '−'}${format.format(Math.abs(delta))}${unit} em relação ao período anterior`;
}

function TeamIndicators({ data }: { data: DashboardData }) {
  const entries = [
    { title: 'Adoção de IA', value: metric(data, 'MET-02'), previous: metric(data, 'MET-02', true), unit: '%', delta: ' p.p.', note: 'Pessoas elegíveis que usaram IA' },
    { title: 'Tokens estimados', value: tokens(data), previous: tokens(data, true), unit: '', delta: ' tokens', note: 'Chamadas × média de tokens por chamada' },
    { title: 'Uso fora da política', value: metric(data, 'MET-09'), previous: metric(data, 'MET-09', true), unit: '%', delta: ' p.p.', note: 'Parcela das chamadas classificadas' },
  ];
  const display = (value: number | null, unit: string) => value === null ? 'Inconclusivo' : `${unit ? format.format(value) : integer.format(value)}${unit}`;
  return <>
    <section aria-label="Indicadores da equipe" className="mt-7 overflow-hidden rounded-2xl bg-maestro-navy text-white">
      <p className="px-6 pt-5 text-xs text-emerald-100">{data.currentPeriod.label} · equipe autorizada</p>
      <div className="grid md:grid-cols-3">{entries.map((item) => <article key={item.title} className="border-b border-white/20 px-6 py-6 last:border-b-0 md:border-b-0 md:border-r md:last:border-r-0">
        <h2 className="text-sm text-emerald-100">{item.title}</h2>
        <p className="mt-2 font-poppins text-3xl font-semibold tabular-nums">{display(item.value, item.unit)}</p>
        <p className="mt-2 text-xs text-emerald-100/80">{item.note}</p>
      </article>)}</div>
    </section>
    <section aria-labelledby="team-change" className="mt-8"><h2 id="team-change" className="font-poppins text-xl font-semibold text-maestro-navy">O que mudou na sua equipe?</h2>
      <div className="mt-3 grid gap-3 md:grid-cols-3">{entries.map((item) => <article key={item.title} className="rounded-2xl bg-white p-5">
        <h3 className="text-sm font-semibold text-maestro-navy">{item.title}</h3>
        <p className="mt-3 text-xs text-slate-500">Período anterior</p>
        <p className="font-poppins text-lg font-semibold tabular-nums text-maestro-navy">{item.previous === null ? '—' : display(item.previous, item.unit)}</p>
        <p className="mt-3 border-t border-slate-100 pt-3 text-sm text-maestro-teal">{comparison(item.value, item.previous, item.delta)}</p>
      </article>)}</div>
    </section>
  </>;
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
    {loading ? <p role="status" className="mt-6 text-sm text-slate-500">Carregando ranking…</p> : error ? <p role="alert" className="mt-6 text-sm text-rose-700">Não foi possível carregar o ranking.</p> : top.length ? <ol className="mt-5 divide-y divide-slate-100">{top.map((person) => <li key={person.funcionarioId} className="flex items-center gap-3 py-3"><span className="w-7 text-sm text-slate-400">{String(person.posicao).padStart(2, '0')}</span><span className="min-w-0 flex-1 truncate text-sm font-medium text-maestro-navy">{person.nome ?? person.funcionarioId}</span><strong className="text-sm tabular-nums text-maestro-navy">{person.pontuacaoFinal?.toFixed(2)}</strong></li>)}</ol> : <p className="mt-6 text-sm text-slate-500">Sem colaboradores elegíveis neste período.</p>}
    <button type="button" aria-expanded={criteriaOpen} onClick={() => setCriteriaOpen(!criteriaOpen)} className="mt-5 inline-flex items-center gap-1 text-xs font-semibold text-maestro-teal">Entender os critérios <ChevronDown size={14} aria-hidden="true"/></button>
    {criteriaOpen && <p className="mt-2 max-w-2xl text-xs leading-5 text-slate-600">A pontuação compara tokens por chamada, sucesso técnico e uso fora da política, com os pesos definidos pela empresa. Pessoas com dados insuficientes não recebem posição. A pontuação é relativa e não mede produtividade.</p>}
  </section>;
}

export function ManagerDashboard() {
  const user = useAuthStore((state) => state.user);
  const [period, setPeriod] = useState<DashboardPeriod>('BIMONTHLY');
  const [referenceMonth, setReferenceMonth] = useState('');
  const previous = new Date(); previous.setDate(1); previous.setMonth(previous.getMonth() - 1);
  const lastCompleteMonth = `${previous.getFullYear()}-${String(previous.getMonth() + 1).padStart(2, '0')}`;
  const { dashboard, loading, error, retry } = useDashboardQuery(getManagerDashboard, { period, ...(referenceMonth ? { referenceMonth } : {}) });
  const failure = error ? dashboardFailure(error) : null;
  if (!user) return null;
  return <AppShell user={user}><main className="mx-auto max-w-[1120px] pb-10">
    <header className="flex flex-wrap items-end justify-between gap-5"><div><p className="text-sm font-semibold text-maestro-teal">Sua equipe em perspectiva</p><h1 className="mt-2 font-poppins text-4xl font-semibold tracking-tight text-maestro-navy">Olá, {user.name.split(' ')[0]}</h1></div><div className="flex flex-wrap gap-3"><label className="text-xs text-slate-500">Mês de referência<input aria-label="Mês de referência" type="month" max={lastCompleteMonth} value={referenceMonth || lastCompleteMonth} onChange={(event) => setReferenceMonth(event.target.value)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy"/></label><label className="text-xs text-slate-500">Período<select aria-label="Período" value={period} onChange={(event) => setPeriod(event.target.value as DashboardPeriod)} className="mt-1 block min-h-10 rounded-lg border border-slate-200 bg-white px-3 text-sm text-maestro-navy">{periods.map((item) => <option key={item.value} value={item.value}>{item.label}</option>)}</select></label></div></header>
    {loading ? <p role="status" className="mt-7 rounded-2xl bg-white p-6 text-sm">Carregando indicadores…</p> : failure ? <div role="alert" className="mt-7 rounded-2xl bg-white p-6 text-sm"><p>{failure.message}</p>{failure.retry && <button type="button" onClick={() => void retry()} className="mt-3 font-semibold text-maestro-teal underline">Tentar novamente</button>}</div> : dashboard ? <TeamIndicators data={dashboard}/> : null}
    <TeamRanking period={period} referenceMonth={referenceMonth || undefined}/>
  </main></AppShell>;
}
