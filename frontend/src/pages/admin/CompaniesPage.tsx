import { Building2, CircleAlert, LoaderCircle, Pencil, Plus, Search, Trash2, X } from 'lucide-react';
import { type FormEvent, useEffect, useMemo, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { useModalFocus } from '../../hooks/useModalFocus';
import { ApiError } from '../../services/api';
import {
  createCompany, deleteCompany, listCompanies, updateCompany,
  type CompanyRecord, type SaveCompanyRequest,
} from '../../services/companies';
import { useAuthStore } from '../../store/authStore';

const blankCompany: SaveCompanyRequest = { nome: '', setor: '', porte: '', quantidadeColaboradores: 0 };
const fieldClass = 'mt-1.5 h-11 w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-maestro-navy outline-none focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15';

function errorText(error: unknown) {
  return error instanceof ApiError || error instanceof Error
    ? error.message
    : 'Não foi possível concluir a operação.';
}

export function CompaniesPage() {
  const user = useAuthStore((state) => state.user);
  const [companies, setCompanies] = useState<CompanyRecord[]>([]);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editingCompany, setEditingCompany] = useState<CompanyRecord | null>(null);
  const [form, setForm] = useState<SaveCompanyRequest>(blankCompany);
  const [formError, setFormError] = useState<string | null>(null);
  const dialogRef = useModalFocus(() => setDrawerOpen(false));

  async function refresh() {
    setLoading(true);
    setError(null);
    try { setCompanies(await listCompanies()); }
    catch (caught) { setError(errorText(caught)); }
    finally { setLoading(false); }
  }

  useEffect(() => { void refresh(); }, []);

  const visibleCompanies = useMemo(() => {
    const normalized = search.trim().toLocaleLowerCase('pt-BR');
    return companies.filter((company) =>
      `${company.nome} ${company.id} ${company.setor}`.toLocaleLowerCase('pt-BR').includes(normalized),
    );
  }, [companies, search]);

  function openCreate() {
    setEditingCompany(null);
    setForm({ ...blankCompany, id: `EMP-${crypto.randomUUID().slice(0, 8).toUpperCase()}` });
    setFormError(null);
    setDrawerOpen(true);
  }

  function openEdit(company: CompanyRecord) {
    setEditingCompany(company);
    setForm({ ...company });
    setFormError(null);
    setDrawerOpen(true);
  }

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSaving(true);
    setFormError(null);
    try {
      if (editingCompany) await updateCompany(editingCompany.id, form);
      else await createCompany(form);
      setDrawerOpen(false);
      await refresh();
    } catch (caught) { setFormError(errorText(caught)); }
    finally { setSaving(false); }
  }

  async function remove(company: CompanyRecord) {
    if (!window.confirm(`Excluir a empresa “${company.nome}”? Esta ação pode ser impedida se houver dados vinculados.`)) return;
    setError(null);
    try { await deleteCompany(company.id); await refresh(); }
    catch (caught) { setError(errorText(caught)); }
  }

  if (!user) return null;
  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-[1400px] pb-10">
        <p className="text-sm font-semibold text-maestro-teal">Administração da plataforma</p>
        <div className="mt-1 flex flex-wrap items-end justify-between gap-4">
          <div><h1 className="font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Empresas</h1><p className="mt-2 text-sm text-slate-500">Cadastre e mantenha as organizações que usam o MAESTRO.</p></div>
          <button type="button" onClick={openCreate} className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-orange px-4 text-sm font-semibold text-white hover:bg-[#df3500]"><Plus size={18} />Cadastrar empresa</button>
        </div>

        <div className="mt-7 rounded-2xl border border-slate-200 bg-white shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-100 p-5">
            <div className="flex items-center gap-2 text-sm font-semibold text-maestro-navy"><Building2 size={18} className="text-maestro-teal" />{companies.length} empresas cadastradas</div>
            <label className="relative block w-full sm:w-80"><span className="sr-only">Buscar empresa</span><Search size={17} className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" /><input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Buscar nome, setor ou identificador" className="h-10 w-full rounded-lg border border-slate-200 pl-9 pr-3 text-sm outline-none focus:border-maestro-teal" /></label>
          </div>
          {error && <div role="alert" className="mx-5 mt-5 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"><CircleAlert size={18} className="mt-0.5 shrink-0" />{error}</div>}
          {loading ? <div role="status" className="flex items-center justify-center gap-2 p-16 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={18} />Carregando empresas…</div>
            : visibleCompanies.length === 0 ? <div className="p-16 text-center"><Building2 size={28} className="mx-auto text-slate-300" /><p className="mt-3 text-sm font-semibold text-maestro-navy">{companies.length ? 'Nenhuma empresa encontrada' : 'Ainda não há empresas cadastradas'}</p><p className="mt-1 text-sm text-slate-500">{companies.length ? 'Tente buscar por outro termo.' : 'Cadastre a primeira empresa para começar.'}</p></div>
              : <div className="overflow-x-auto"><table className="w-full min-w-[760px] text-left"><thead className="bg-slate-50 text-xs uppercase tracking-wide text-slate-500"><tr><th className="px-5 py-3 font-semibold">Empresa</th><th className="px-5 py-3 font-semibold">Setor</th><th className="px-5 py-3 font-semibold">Porte</th><th className="px-5 py-3 font-semibold">Colaboradores</th><th className="px-5 py-3 text-right font-semibold">Ações</th></tr></thead><tbody>{visibleCompanies.map((company) => <tr key={company.id} className="border-t border-slate-100"><td className="px-5 py-4"><p className="font-semibold text-maestro-navy">{company.nome}</p><p className="mt-0.5 text-xs text-slate-400">{company.id}</p></td><td className="px-5 py-4 text-sm text-slate-600">{company.setor}</td><td className="px-5 py-4 text-sm text-slate-600">{company.porte}</td><td className="px-5 py-4 text-sm text-slate-600">{company.quantidadeColaboradores.toLocaleString('pt-BR')}</td><td className="px-5 py-4"><div className="flex justify-end gap-2"><button type="button" onClick={() => openEdit(company)} aria-label={`Editar ${company.nome}`} className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 hover:text-maestro-navy"><Pencil size={17} /></button><button type="button" onClick={() => void remove(company)} aria-label={`Excluir ${company.nome}`} className="rounded-lg p-2 text-slate-500 hover:bg-red-50 hover:text-red-600"><Trash2 size={17} /></button></div></td></tr>)}</tbody></table></div>}
        </div>
      </section>
      {drawerOpen && <div className="fixed inset-0 z-50"><button type="button" aria-label="Fechar formulário" onClick={() => setDrawerOpen(false)} className="absolute inset-0 bg-maestro-navy/40" /><aside ref={dialogRef} role="dialog" aria-modal="true" aria-labelledby="company-form-title" tabIndex={-1} className="absolute inset-y-0 right-0 flex w-full max-w-xl flex-col bg-white shadow-2xl"><header className="flex items-start justify-between border-b border-slate-200 px-6 py-5"><div><p className="text-xs font-semibold uppercase tracking-wider text-maestro-teal">Empresas</p><h2 id="company-form-title" className="mt-1 font-poppins text-xl font-semibold text-maestro-navy">{editingCompany ? 'Editar empresa' : 'Cadastrar empresa'}</h2></div><button type="button" aria-label="Fechar" onClick={() => setDrawerOpen(false)} className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"><X size={20} /></button></header>{formError && <div role="alert" className="mx-6 mt-5 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700">{formError}</div>}<form onSubmit={save} className="flex min-h-0 flex-1 flex-col"><div className="flex-1 space-y-5 overflow-y-auto p-6"><label className="block text-sm font-medium text-slate-700">Nome da empresa<input required maxLength={200} value={form.nome} onChange={(event) => setForm({ ...form, nome: event.target.value })} className={fieldClass} /></label><label className="block text-sm font-medium text-slate-700">Setor<input required maxLength={150} value={form.setor} onChange={(event) => setForm({ ...form, setor: event.target.value })} className={fieldClass} /></label><label className="block text-sm font-medium text-slate-700">Porte<input required maxLength={50} placeholder="Ex.: Pequena, Média ou Grande" value={form.porte} onChange={(event) => setForm({ ...form, porte: event.target.value })} className={fieldClass} /></label><label className="block text-sm font-medium text-slate-700">Quantidade de colaboradores<input required min={0} type="number" value={form.quantidadeColaboradores} onChange={(event) => setForm({ ...form, quantidadeColaboradores: Number(event.target.value) })} className={fieldClass} /></label><label className="block text-sm font-medium text-slate-700">Identificador<input disabled value={form.id ?? ''} className={`${fieldClass} disabled:bg-slate-50 disabled:text-slate-500`} /><span className="mt-1 block text-xs text-slate-400">Identificador estável usado pelos vínculos da empresa.</span></label></div><footer className="flex justify-end gap-3 border-t border-slate-200 px-6 py-4"><button type="button" disabled={saving} onClick={() => setDrawerOpen(false)} className="h-11 rounded-lg border border-slate-300 px-5 text-sm font-semibold text-slate-600">Cancelar</button><button disabled={saving} type="submit" className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white disabled:opacity-60">{saving && <LoaderCircle className="animate-spin" size={17} />}{editingCompany ? 'Salvar alterações' : 'Cadastrar empresa'}</button></footer></form></aside></div>}
    </AppShell>
  );
}
