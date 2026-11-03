import { useEffect, useState, type FormEvent } from 'react';
import { Pencil, Plus, Search, X } from 'lucide-react';
import { AppShell } from '../../components/layout/AppShell';
import { useModalFocus } from '../../hooks/useModalFocus';
import { ApiError } from '../../services/api';
import { useAuthStore } from '../../store/authStore';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';
import { getPeopleCatalogs, type CatalogOption } from '../../services/people';
import { saveJobRole } from '../../services/jobRoles';

export function JobRolesPage() {
  const user = useAuthStore(s => s.user);
  const selected = usePlatformCompanyStore(s => s.selectedCompany);
  const companyId = user?.accessRole === 'PLATFORM_ADMIN' ? selected?.id : user?.company?.id;
  const [roles, setRoles] = useState<CatalogOption[]>([]);
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [reload, setReload] = useState(0);
  const [editor, setEditor] = useState<{ companyId: string; role?: CatalogOption } | null>(null);
  useEffect(() => {
    const controller = new AbortController();
    setRoles([]); setError(''); setEditor(null);
    if (!companyId) { setLoading(false); return; }
    setLoading(true);
    getPeopleCatalogs(controller.signal, companyId).then(result => {
      if (!controller.signal.aborted) setRoles(result.cargos.filter(c => c.empresaId === companyId));
    }).catch(e => { if (!controller.signal.aborted) setError(e instanceof ApiError ? e.message : 'Não foi possível carregar os cargos.'); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [companyId, reload]);
  if (!user) return null;
  const filtered = roles.filter(r => r.nome.toLocaleLowerCase('pt-BR').includes(search.trim().toLocaleLowerCase('pt-BR'))).sort((a,b) => a.nome.localeCompare(b.nome, 'pt-BR'));
  return <AppShell user={user}><section className="mx-auto max-w-[1500px]">
    <div className="flex flex-wrap items-start justify-between gap-5"><div><p className="text-sm font-semibold text-maestro-teal">Administração</p><h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Cargos e funções</h1><p className="mt-2 text-sm text-slate-500">Cadastre os cargos utilizados na organização dos colaboradores.</p></div><button disabled={!companyId || loading} onClick={() => companyId && setEditor({ companyId })} className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white disabled:opacity-50"><Plus size={18}/> Cadastrar cargo</button></div>
    {!companyId && <p role="status" className="mt-6 rounded-xl bg-amber-50 p-4 text-sm text-amber-900">Selecione uma empresa em Análises para gerenciar seus cargos.</p>}
    <div className="mt-8 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm"><label className="relative m-4 block"><span className="sr-only">Pesquisar cargo</span><Search size={18} className="absolute left-3 top-3 text-slate-400"/><input value={search} onChange={e => setSearch(e.target.value)} placeholder="Pesquisar por cargo" className="h-11 w-full rounded-lg border border-slate-300 pl-10 pr-3 text-sm"/></label>
      {error && <div role="alert" className="m-4 rounded-lg bg-red-50 p-3 text-sm text-red-700">{error} <button onClick={() => setReload(n => n + 1)} className="underline">Tentar novamente</button></div>}
      <table className="w-full text-left text-sm"><thead className="border-y border-slate-200 bg-slate-50"><tr><th className="px-5 py-4 font-semibold">Cargo / função</th><th className="px-5 py-4 text-right font-semibold">Ações</th></tr></thead><tbody>{loading ? <tr><td colSpan={2} className="p-5" role="status">Carregando cargos…</td></tr> : filtered.map(role => <tr key={role.id} className="border-b border-slate-100"><td className="px-5 py-4 text-maestro-navy">{role.nome}</td><td className="px-5 py-4 text-right"><button onClick={() => setEditor({ companyId: role.empresaId, role })} aria-label={`Editar ${role.nome}`} className="inline-flex items-center gap-2 text-maestro-teal"><Pencil size={16}/> Editar</button></td></tr>)}{!loading && !error && !filtered.length && <tr><td colSpan={2} className="p-5 text-slate-500">{search ? 'Nenhum cargo encontrado.' : 'Nenhum cargo cadastrado.'}</td></tr>}</tbody></table><p className="p-4 text-xs text-slate-500">{filtered.length} cargo(s)</p>
    </div>{editor && <RoleEditor key={editor.companyId + (editor.role?.id ?? 'new')} companyId={editor.companyId} role={editor.role} close={() => setEditor(null)} saved={() => { setEditor(null); setReload(n => n + 1); }}/>}</section></AppShell>;
}

function RoleEditor({ companyId, role, close, saved }: { companyId: string; role?: CatalogOption; close: () => void; saved: () => void }) {
  const [name, setName] = useState(role?.nome ?? '');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const ref = useModalFocus<HTMLDivElement>(() => { if (!saving) close(); });
  async function submit(e: FormEvent) {
    e.preventDefault(); if (saving || !name.trim()) return;
    setSaving(true); setError('');
    try { await saveJobRole(companyId, name.trim(), role?.id); saved(); }
    catch (caught) { setError(caught instanceof ApiError ? caught.message : 'Não foi possível salvar o cargo.'); }
    finally { setSaving(false); }
  }
  return <div className="fixed inset-0 z-50 flex justify-end bg-black/30"><div ref={ref} role="dialog" aria-modal="true" aria-labelledby="job-role-title" className="h-full w-full max-w-md overflow-y-auto bg-white p-6 shadow-xl"><div className="flex items-center justify-between"><h2 id="job-role-title" className="font-poppins text-xl font-semibold text-maestro-navy">{role ? 'Editar cargo' : 'Cadastrar cargo'}</h2><button disabled={saving} onClick={close} aria-label="Fechar"><X size={20}/></button></div><form onSubmit={submit} className="mt-8"><label className="block text-sm font-medium text-maestro-navy">Nome do cargo / função<input required maxLength={150} value={name} disabled={saving} onChange={e => setName(e.target.value)} className="mt-2 h-11 w-full rounded-lg border border-slate-300 px-3" placeholder="Ex.: Analista de dados"/></label>{error && <p role="alert" className="mt-4 text-sm text-red-700">{error}</p>}<div className="mt-6 flex justify-end gap-3"><button type="button" disabled={saving} onClick={close} className="rounded-lg border border-slate-300 px-4 py-3 text-sm">Cancelar</button><button disabled={saving || !name.trim()} className="rounded-lg bg-maestro-orange px-4 py-3 text-sm font-semibold text-white disabled:opacity-50">{saving ? 'Salvando…' : 'Salvar cargo'}</button></div></form></div></div>;
}
