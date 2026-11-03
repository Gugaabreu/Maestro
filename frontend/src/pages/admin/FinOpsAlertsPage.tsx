import {
  AlertTriangle, BadgeDollarSign, CalendarRange, CheckCircle2, ChevronLeft,
  ChevronRight, FileQuestion, KeyRound, LoaderCircle, RotateCcw, X,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { useModalFocus } from '../../hooks/useModalFocus';
import { ApiError } from '../../services/api';
import {
  getAlert, listAlerts, resolveAlert, type AlertCategory, type AlertPage,
  type AlertSeverity, type AlertStatus, type FinOpsAlert,
} from '../../services/alerts';
import { useAuthStore } from '../../store/authStore';

const categoryLabel: Record<AlertCategory, string> = {
  ORCAMENTO: 'Orçamento', LICENCA: 'Licença', FATURA_AUSENTE: 'Fatura ausente',
};
const categoryIcon = { ORCAMENTO: BadgeDollarSign, LICENCA: KeyRound, FATURA_AUSENTE: FileQuestion };
const emptyPage: AlertPage = {
  itens: [], pagina: 0, tamanho: 20, totalElementos: 0n, totalPaginas: 0,
  totaisPorStatus: { ativos: 0n, resolvidos: 0n },
};

function formatDate(value: string) {
  return new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value));
}

function periodValidation(start: string, end: string) {
  if (!start && !end) return null;
  if (!start || !end) return 'Informe os períodos inicial e final.';
  if (start > end) return 'O período inicial deve ser anterior ou igual ao período final.';
  const [startYear, startMonth] = start.split('-').map(Number);
  const [endYear, endMonth] = end.split('-').map(Number);
  const numberOfMonths = (endYear * 12 + endMonth) - (startYear * 12 + startMonth) + 1;
  return numberOfMonths > 24 ? 'O intervalo máximo para consulta é de 24 meses.' : null;
}

function AlertDetail({ alertId, onClose, onResolved }: {
  alertId: string; onClose: () => void; onResolved: () => void;
}) {
  const dialogRef = useModalFocus(onClose);
  const [alert, setAlert] = useState<FinOpsAlert | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    getAlert(alertId, controller.signal).then(setAlert).catch((caught) => {
      if (!(caught instanceof DOMException && caught.name === 'AbortError')) {
        setError(caught instanceof ApiError ? caught.message : 'Não foi possível carregar o alerta.');
      }
    }).finally(() => setLoading(false));
    return () => controller.abort();
  }, [alertId]);

  async function handleResolve() {
    setSaving(true);
    setError(null);
    try {
      setAlert(await resolveAlert(alertId));
      onResolved();
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Não foi possível resolver o alerta.');
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 bg-maestro-navy/40">
      <button aria-label="Fechar detalhe" className="absolute inset-0" onClick={onClose} />
      <aside ref={dialogRef} role="dialog" aria-modal="true" aria-label="Detalhe do alerta" tabIndex={-1} className="absolute inset-y-0 right-0 flex w-full max-w-2xl flex-col bg-white shadow-2xl">
        <header className="flex items-start justify-between border-b border-slate-200 px-6 py-5">
          <div><p className="text-xs font-semibold uppercase tracking-wider text-maestro-teal">Alerta FinOps</p><h2 className="mt-1 font-poppins text-xl font-semibold text-maestro-navy">Detalhes e evidências</h2></div>
          <button type="button" aria-label="Fechar" onClick={onClose} className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"><X size={20} /></button>
        </header>
        <div className="flex-1 overflow-y-auto p-6">
          {loading && <div role="status" className="flex items-center gap-2 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={18} />Carregando detalhe…</div>}
          {error && <div role="alert" className="rounded-xl bg-red-50 p-4 text-sm text-red-700">{error}</div>}
          {alert && <div className="space-y-6">
            <div><div className="flex flex-wrap gap-2"><Badge text={categoryLabel[alert.categoria]} /><Severity value={alert.severidade} /><Badge text={alert.status === 'ATIVO' ? 'Ativo' : 'Resolvido'} /></div><h3 className="mt-4 text-xl font-semibold text-maestro-navy">{alert.titulo}</h3><p className="mt-2 text-sm leading-6 text-slate-600">{alert.causa}</p></div>
            <section><h4 className="text-sm font-semibold text-maestro-navy">Evidências</h4><dl className="mt-3 grid gap-3 sm:grid-cols-2">{alert.evidencias.map((evidence) => <div key={evidence.chave} className="rounded-xl border border-slate-200 bg-slate-50 p-4"><dt className="text-xs font-medium text-slate-500">{evidence.rotulo}</dt><dd className="mt-1 font-semibold text-maestro-navy">{evidence.valor}{evidence.unidade ? ` ${evidence.unidade}` : ''}</dd></div>)}</dl></section>
            <section className="rounded-xl bg-teal-50 p-4"><h4 className="text-sm font-semibold text-maestro-navy">Ação recomendada</h4>{alert.acaoRecomendada ? <p className="mt-2 text-sm leading-6 text-slate-700">{alert.acaoRecomendada}</p> : <p className="mt-2 text-sm text-slate-500">Nenhuma ação recomendada foi informada.</p>}</section>
            <dl className="grid gap-4 border-t border-slate-200 pt-5 text-sm sm:grid-cols-2"><div><dt className="text-slate-400">Período</dt><dd className="font-medium text-slate-700">{alert.periodo}</dd></div><div><dt className="text-slate-400">Última atualização</dt><dd className="font-medium text-slate-700">{formatDate(alert.atualizadoEm)}</dd></div>{alert.resolvidoEm && <div><dt className="text-slate-400">Resolvido em</dt><dd className="font-medium text-slate-700">{formatDate(alert.resolvidoEm)}</dd></div>}</dl>
          </div>}
        </div>
        {alert?.status === 'ATIVO' && <footer className="flex justify-end border-t border-slate-200 px-6 py-4"><button disabled={saving} onClick={() => void handleResolve()} className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-teal px-5 text-sm font-semibold text-white disabled:opacity-60">{saving ? <LoaderCircle className="animate-spin" size={17} /> : <CheckCircle2 size={17} />}Marcar como resolvido</button></footer>}
      </aside>
    </div>
  );
}

function Badge({ text }: { text: string }) {
  return <span className="rounded-full bg-slate-100 px-2.5 py-1 text-xs font-semibold text-slate-600">{text}</span>;
}
function Severity({ value }: { value: AlertSeverity }) {
  return <span className={`rounded-full px-2.5 py-1 text-xs font-semibold ${value === 'CRITICO' ? 'bg-red-50 text-red-700' : 'bg-amber-50 text-amber-700'}`}>{value === 'CRITICO' ? 'Crítico' : 'Aviso'}</span>;
}

export function FinOpsAlertsPage() {
  const user = useAuthStore((state) => state.user);
  const [status, setStatus] = useState<AlertStatus>('ATIVO');
  const [category, setCategory] = useState<AlertCategory | ''>('');
  const [severity, setSeverity] = useState<AlertSeverity | ''>('');
  const [periodStart, setPeriodStart] = useState('');
  const [periodEnd, setPeriodEnd] = useState('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<AlertPage>(emptyPage);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reload, setReload] = useState(0);
  const [selectedId, setSelectedId] = useState<string | null>(null);

  useEffect(() => setPage(0), [status, category, severity, periodStart, periodEnd]);
  useEffect(() => {
    if (periodValidation(periodStart, periodEnd)) {
      setLoading(false);
      setError(null);
      return undefined;
    }
    const controller = new AbortController();
    setLoading(true); setError(null);
    listAlerts({
      status, categorias: category ? [category] : undefined,
      severidades: severity ? [severity] : undefined,
      periodoInicio: periodStart || undefined, periodoFim: periodEnd || undefined,
      pagina: page, tamanho: 20,
    }, controller.signal).then(setData).catch((caught) => {
      if (!(caught instanceof DOMException && caught.name === 'AbortError')) setError(caught instanceof ApiError ? caught.message : 'Não foi possível carregar os alertas.');
    }).finally(() => setLoading(false));
    return () => controller.abort();
  }, [status, category, severity, periodStart, periodEnd, page, reload]);

  if (!user) return null;
  const periodError = periodValidation(periodStart, periodEnd);
  const totalPages = Math.max(1, data.totalPaginas);

  return <AppShell user={user}><section className="mx-auto max-w-[1500px] pb-8">
    <header><p className="text-sm font-semibold text-maestro-teal">FinOps</p><h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Alertas financeiros</h1><p className="mt-2 max-w-3xl text-sm leading-6 text-slate-500">Acompanhe desvios de orçamento, licenças e faturas que exigem atenção.</p></header>
    <div className="mt-7 flex border-b border-slate-200" role="tablist" aria-label="Situação dos alertas">{(['ATIVO', 'RESOLVIDO'] as AlertStatus[]).map((item) => <button key={item} role="tab" aria-selected={status === item} onClick={() => setStatus(item)} className={`border-b-2 px-5 py-3 text-sm font-semibold ${status === item ? 'border-maestro-orange text-maestro-navy' : 'border-transparent text-slate-500'}`}>{item === 'ATIVO' ? 'Ativos' : 'Resolvidos'} <span className="ml-1 rounded-full bg-slate-100 px-2 py-0.5 text-xs">{String(item === 'ATIVO' ? data.totaisPorStatus.ativos : data.totaisPorStatus.resolvidos)}</span></button>)}</div>
    <div className="mt-5 grid gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm sm:grid-cols-2 xl:grid-cols-4">
      <label className="text-xs font-semibold text-slate-500">Categoria<select aria-label="Categoria" value={category} onChange={(e) => setCategory(e.target.value as AlertCategory | '')} className="mt-1.5 h-10 w-full rounded-lg border border-slate-300 px-3 text-sm"><option value="">Todas</option><option value="ORCAMENTO">Orçamento</option><option value="LICENCA">Licença</option><option value="FATURA_AUSENTE">Fatura ausente</option></select></label>
      <label className="text-xs font-semibold text-slate-500">Severidade<select aria-label="Severidade" value={severity} onChange={(e) => setSeverity(e.target.value as AlertSeverity | '')} className="mt-1.5 h-10 w-full rounded-lg border border-slate-300 px-3 text-sm"><option value="">Todas</option><option value="AVISO">Aviso</option><option value="CRITICO">Crítico</option></select></label>
      <label className="text-xs font-semibold text-slate-500">Período inicial<input aria-label="Período inicial" type="month" value={periodStart} onChange={(e) => setPeriodStart(e.target.value)} className="mt-1.5 h-10 w-full rounded-lg border border-slate-300 px-3 text-sm" /></label>
      <label className="text-xs font-semibold text-slate-500">Período final<input aria-label="Período final" type="month" value={periodEnd} onChange={(e) => setPeriodEnd(e.target.value)} className="mt-1.5 h-10 w-full rounded-lg border border-slate-300 px-3 text-sm" /></label>
    </div>
    {periodError && <p role="alert" className="mt-2 text-sm text-red-600">{periodError}</p>}
    <div className="mt-5">
      {loading && <div role="status" className="flex min-h-56 items-center justify-center rounded-2xl border border-slate-200 bg-white text-sm text-slate-500"><LoaderCircle className="mr-2 animate-spin" size={20} />Carregando alertas…</div>}
      {!loading && error && <div role="alert" className="flex min-h-56 flex-col items-center justify-center rounded-2xl border border-red-100 bg-white p-6 text-center"><AlertTriangle className="text-red-500" /><p className="mt-3 text-sm text-slate-600">{error}</p><button onClick={() => setReload((value) => value + 1)} className="mt-4 inline-flex items-center gap-2 rounded-lg border border-slate-300 px-4 py-2 text-sm font-semibold"><RotateCcw size={16} />Tentar novamente</button></div>}
      {!loading && !error && data.itens.length === 0 && <div className="flex min-h-56 flex-col items-center justify-center rounded-2xl border border-slate-200 bg-white p-6 text-center"><CheckCircle2 className="text-maestro-teal" size={32} /><h2 className="mt-3 font-semibold text-maestro-navy">Nenhum alerta {status === 'ATIVO' ? 'ativo' : 'resolvido'} encontrado</h2><p className="mt-1 text-sm text-slate-500">Ajuste os filtros para consultar outro período.</p></div>}
      {!loading && !error && data.itens.length > 0 && <ul className="grid gap-4 lg:grid-cols-2">{data.itens.map((alert) => { const Icon = categoryIcon[alert.categoria]; return <li key={alert.id}><button onClick={() => setSelectedId(alert.id)} className="w-full rounded-2xl border border-slate-200 bg-white p-5 text-left shadow-sm transition hover:border-maestro-teal/40 hover:shadow-md"><div className="flex items-start gap-4"><span className="rounded-xl bg-slate-100 p-3 text-maestro-teal"><Icon size={22} /></span><div className="min-w-0 flex-1"><div className="flex flex-wrap gap-2"><Badge text={categoryLabel[alert.categoria]} /><Severity value={alert.severidade} /></div><h2 className="mt-3 font-semibold text-maestro-navy">{alert.titulo}</h2><p className="mt-1 line-clamp-2 text-sm leading-6 text-slate-500">{alert.causa}</p><div className="mt-4 flex items-center justify-between text-xs text-slate-400"><span className="inline-flex items-center gap-1"><CalendarRange size={14} />{alert.periodo}</span><span>Atualizado em {formatDate(alert.atualizadoEm)}</span></div></div></div></button></li>; })}</ul>}
    </div>
    {!loading && !error && data.totalPaginas > 1 && <nav aria-label="Paginação dos alertas" className="mt-6 flex items-center justify-end gap-3"><button aria-label="Página anterior" disabled={page === 0} onClick={() => setPage((value) => value - 1)} className="rounded-lg border border-slate-300 p-2 disabled:opacity-40"><ChevronLeft size={18} /></button><span className="text-sm text-slate-500">Página {page + 1} de {totalPages}</span><button aria-label="Próxima página" disabled={page + 1 >= totalPages} onClick={() => setPage((value) => value + 1)} className="rounded-lg border border-slate-300 p-2 disabled:opacity-40"><ChevronRight size={18} /></button></nav>}
    {selectedId && <AlertDetail alertId={selectedId} onClose={() => setSelectedId(null)} onResolved={() => setReload((value) => value + 1)} />}
  </section></AppShell>;
}
