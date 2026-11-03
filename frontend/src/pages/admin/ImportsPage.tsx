import {
  CheckCircle2, ChevronLeft, ChevronRight, CircleAlert, Clock3, Eye,
  FileCheck2, FileWarning, LoaderCircle, RefreshCw, X,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { ApiError } from '../../services/api';
import {
  getImportBatch, getImportPreview, getImportReport, listImportAttempts,
  type ImportAttempt, type ImportBatch, type ImportPreview, type ImportReport,
} from '../../services/importacoes';
import { useAuthStore } from '../../store/authStore';

const pageSize = 20;

function startOfPeriod() {
  const date = new Date();
  date.setUTCDate(date.getUTCDate() - 30);
  return date.toISOString();
}

function formatDate(value: string | null) {
  return value ? new Intl.DateTimeFormat('pt-BR', { dateStyle: 'short', timeStyle: 'short' }).format(new Date(value)) : '—';
}

function label(value: string | null) {
  return value ? value.replaceAll('_', ' ') : 'Não identificado';
}

export function ImportsPage() {
  const user = useAuthStore((state) => state.user);
  const companyId = user?.company?.id;
  const [attempts, setAttempts] = useState<ImportAttempt[]>([]);
  const [report, setReport] = useState<ImportReport | null>(null);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [reload, setReload] = useState(0);
  const [selected, setSelected] = useState<{ batch: ImportBatch; preview: ImportPreview } | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);

  useEffect(() => {
    if (!companyId) return;
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    const end = new Date(Date.now() + 60_000).toISOString();
    Promise.all([
      listImportAttempts(companyId, page, pageSize, controller.signal),
      getImportReport(companyId, startOfPeriod(), end, controller.signal),
    ]).then(([history, summary]) => {
      setAttempts(history.itens);
      setTotalPages(history.totalPaginas);
      setReport(summary);
    }).catch((caught) => {
      if (!(caught instanceof DOMException && caught.name === 'AbortError')) {
        setError(caught instanceof ApiError ? caught.message : 'Não foi possível consultar as importações.');
      }
    }).finally(() => setLoading(false));
    return () => controller.abort();
  }, [companyId, page, reload]);

  if (!user) return null;

  async function openDetails(attempt: ImportAttempt) {
    if (!companyId || !attempt.loteId) return;
    setDetailLoading(true);
    setError(null);
    try {
      const [batch, preview] = await Promise.all([
        getImportBatch(companyId, attempt.loteId),
        getImportPreview(companyId, attempt.loteId),
      ]);
      setSelected({ batch, preview });
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Não foi possível consultar o lote.');
    } finally {
      setDetailLoading(false);
    }
  }

  const reconciled = report
    ? report.total === report.aceitos + report.rejeitados + report.corrigidos + report.pendentes + report.cancelados
    : null;

  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-[1500px] pb-8">
        <header className="flex flex-col justify-between gap-4 sm:flex-row sm:items-start">
          <div>
            <p className="text-sm font-semibold text-maestro-teal">Administração</p>
            <h1 className="mt-1 font-poppins text-3xl font-semibold text-maestro-navy">Importações</h1>
            <p className="mt-2 max-w-3xl text-sm leading-6 text-slate-500">Acompanhe o processamento real dos CSVs, a qualidade das linhas e a rastreabilidade dos lotes do seu tenant.</p>
          </div>
          <button type="button" onClick={() => setReload((value) => value + 1)} disabled={loading} className="inline-flex h-11 items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-4 text-sm font-semibold text-slate-600 disabled:opacity-50">
            <RefreshCw size={17} className={loading ? 'animate-spin' : ''} /> Atualizar
          </button>
        </header>

        {!companyId && <div role="alert" className="mt-6 rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">O usuário autenticado não possui empresa vinculada.</div>}
        {error && <div role="alert" className="mt-6 flex gap-2 rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700"><CircleAlert size={18} />{error}</div>}

        <div className="mt-7 grid gap-4 sm:grid-cols-2 xl:grid-cols-5">
          <SummaryCard title="Aceitos" value={report?.aceitos} icon={<CheckCircle2 />} tone="emerald" />
          <SummaryCard title="Rejeitados" value={report?.rejeitados} icon={<FileWarning />} tone="rose" />
          <SummaryCard title="Corrigidos" value={report?.corrigidos} icon={<FileCheck2 />} tone="blue" />
          <SummaryCard title="Pendentes" value={report?.pendentes} icon={<Clock3 />} tone="amber" />
          <SummaryCard title="Total" value={report?.total} icon={<FileCheck2 />} tone="slate" />
        </div>

        {reconciled !== null && <div className={`mt-4 rounded-lg border px-4 py-3 text-sm ${reconciled ? 'border-emerald-200 bg-emerald-50 text-emerald-800' : 'border-red-200 bg-red-50 text-red-700'}`}>
          {reconciled ? 'Relatório reconciliado: aceitos, rejeitados, corrigidos, pendentes e cancelados correspondem ao total.' : 'As contagens do relatório não estão reconciliadas.'}
        </div>}

        <div className="mt-6 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="border-b border-slate-200 px-5 py-4"><h2 className="font-semibold text-maestro-navy">Histórico de tentativas</h2><p className="mt-1 text-xs text-slate-500">Inclui falhas anteriores à criação do lote.</p></div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[1050px] border-collapse">
              <thead><tr className="border-b border-slate-200 bg-slate-50/70">
                {['Arquivo', 'Tipo', 'Versão', 'Status', 'Resultado', 'Início', 'Ações'].map((heading) => <th key={heading} className="px-5 py-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">{heading}</th>)}
              </tr></thead>
              <tbody className={loading ? 'opacity-50' : ''}>{attempts.map((attempt) => <tr key={attempt.id} className="border-b border-slate-100 last:border-0">
                <td className="px-5 py-4"><span className="block text-sm font-semibold text-slate-700">{attempt.nomeArquivo}</span><span className="text-xs text-slate-400">{attempt.id}</span></td>
                <td className="px-5 py-4 text-sm text-slate-600">{label(attempt.tipoArquivo)}</td>
                <td className="px-5 py-4 text-sm text-slate-600">{attempt.versaoProcessamento ?? '—'}</td>
                <td className="px-5 py-4"><StatusBadge status={attempt.status} /></td>
                <td className="px-5 py-4 text-xs text-slate-500">{attempt.aceitos} aceitos · {attempt.rejeitados} rejeitados · {attempt.corrigidos} corrigidos · {attempt.pendentes} pendentes · {attempt.cancelados} cancelados{attempt.codigoFalha ? ` · ${attempt.codigoFalha}` : ''}</td>
                <td className="px-5 py-4 text-sm text-slate-500">{formatDate(attempt.iniciadaEm)}</td>
                <td className="px-5 py-4"><button type="button" aria-label={`Ver lote de ${attempt.nomeArquivo}`} disabled={!attempt.loteId || detailLoading} onClick={() => void openDetails(attempt)} className="rounded-lg p-2 text-slate-400 hover:bg-slate-100 hover:text-maestro-teal disabled:opacity-30"><Eye size={18} /></button></td>
              </tr>)}</tbody>
            </table>
            {loading && !attempts.length && <div className="flex justify-center gap-2 py-14 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={20} /> Carregando importações...</div>}
            {!loading && !attempts.length && companyId && <div className="py-14 text-center text-sm text-slate-500">Nenhuma tentativa de importação encontrada.</div>}
          </div>
          <div className="flex items-center justify-end gap-3 border-t border-slate-200 px-5 py-4"><button type="button" aria-label="Página anterior" disabled={page === 0} onClick={() => setPage((value) => value - 1)} className="rounded-md border p-1.5 disabled:opacity-40"><ChevronLeft size={17} /></button><span className="text-sm text-slate-500">{page + 1} de {Math.max(1, totalPages)}</span><button type="button" aria-label="Próxima página" disabled={page + 1 >= totalPages} onClick={() => setPage((value) => value + 1)} className="rounded-md border p-1.5 disabled:opacity-40"><ChevronRight size={17} /></button></div>
        </div>
      </section>
      {selected && <DetailsDrawer data={selected} onClose={() => setSelected(null)} />}
    </AppShell>
  );
}

function SummaryCard({ title, value, icon, tone }: { title: string; value?: number; icon: React.ReactNode; tone: 'emerald' | 'rose' | 'blue' | 'amber' | 'slate' }) {
  const colors = { emerald: 'bg-emerald-50 text-emerald-700', rose: 'bg-rose-50 text-rose-700', blue: 'bg-sky-50 text-sky-700', amber: 'bg-amber-50 text-amber-700', slate: 'bg-slate-100 text-slate-600' };
  return <article className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm"><div className={`inline-flex rounded-lg p-2 ${colors[tone]}`}>{icon}</div><p className="mt-3 text-xs font-semibold uppercase tracking-wide text-slate-400">{title}</p><p className="mt-1 text-2xl font-semibold text-maestro-navy">{value ?? '—'}</p></article>;
}

function StatusBadge({ status }: { status: ImportAttempt['status'] }) {
  const success = status === 'CONFIRMADO' || status === 'PRONTO';
  const failure = status === 'FALHOU' || status === 'COM_ERROS';
  return <span className={`inline-flex rounded-full px-2.5 py-1 text-xs font-semibold ${success ? 'bg-emerald-50 text-emerald-700' : failure ? 'bg-red-50 text-red-700' : 'bg-slate-100 text-slate-600'}`}>{label(status)}</span>;
}

function DetailsDrawer({ data, onClose }: { data: { batch: ImportBatch; preview: ImportPreview }; onClose: () => void }) {
  return <div className="fixed inset-0 z-50"><button type="button" aria-label="Fechar painel" onClick={onClose} className="absolute inset-0 bg-maestro-navy/35" /><aside role="dialog" aria-modal="true" aria-label="Detalhes do lote" className="absolute inset-y-0 right-0 flex w-full max-w-3xl flex-col bg-white shadow-2xl"><header className="flex items-start justify-between border-b px-6 py-5"><div><p className="text-xs font-semibold uppercase text-maestro-teal">Lote {data.batch.versaoProcessamento}</p><h2 className="mt-1 font-poppins text-xl font-semibold text-maestro-navy">{data.batch.nomeArquivo}</h2><p className="mt-1 text-xs text-slate-400">{data.batch.id}</p></div><button type="button" aria-label="Fechar" onClick={onClose} className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"><X size={20} /></button></header><div className="flex-1 overflow-y-auto p-6"><div className="grid gap-3 sm:grid-cols-3"><Detail label="Status" value={label(data.batch.status)} /><Detail label="Tipo" value={label(data.batch.tipoArquivo)} /><Detail label="Esquema" value={data.batch.versaoEsquema} /><Detail label="Total" value={String(data.batch.totalLinhas)} /><Detail label="Válidas" value={String(data.batch.linhasValidas)} /><Detail label="Inválidas" value={String(data.batch.linhasInvalidas)} /></div><h3 className="mt-7 border-b pb-2 text-sm font-semibold text-maestro-navy">Preview das primeiras linhas</h3><div className="mt-3 space-y-2">{data.preview.linhas.map((line) => <div key={line.numero} className={`rounded-lg border p-3 text-sm ${line.valida ? 'border-slate-200' : 'border-red-200 bg-red-50'}`}><div className="flex justify-between"><span className="font-semibold text-slate-600">Linha {line.numero}</span><span className={line.valida ? 'text-emerald-700' : 'text-red-700'}>{line.valida ? 'Válida' : 'Rejeitada'}</span></div>{line.erro && <p className="mt-2 text-xs text-red-700">{line.erro}</p>}</div>)}</div></div></aside></div>;
}

function Detail({ label: title, value }: { label: string; value: string }) {
  return <div className="rounded-lg bg-slate-50 p-3"><p className="text-xs text-slate-400">{title}</p><p className="mt-1 text-sm font-semibold text-slate-700">{value}</p></div>;
}
