import {
  Building2, ChevronLeft, ChevronRight, ChevronsUpDown, CircleAlert, Eye,
  LoaderCircle, Pencil, Plus, Power, Search, UserRound, UsersRound, X,
} from 'lucide-react';
import { FormEvent, useEffect, useMemo, useState } from 'react';
import { AppShell } from '../../components/layout/AppShell';
import { useModalFocus } from '../../hooks/useModalFocus';
import { ApiError } from '../../services/api';
import {
  createDepartment, getDepartment, getDepartmentCatalogs, listDepartments,
  updateDepartment, updateDepartmentStatus,
  type DepartmentCatalogs, type DepartmentDetails, type DepartmentRecord,
  type SaveDepartmentRequest,
} from '../../services/departments';
import { useAuthStore } from '../../store/authStore';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';

type StatusFilter = '' | 'true' | 'false';
type SortField = 'nome' | 'empresa' | 'gerente' | 'colaboradores' | 'status';

const emptyCatalogs: DepartmentCatalogs = { empresas: [], gerentes: [] };
const emptyForm: SaveDepartmentRequest = {
  id: '', empresaId: '', nome: '', gerenteId: undefined, ativo: true,
};

function errorMessage(error: unknown, fallback: string) {
  return error instanceof ApiError || error instanceof Error ? error.message : fallback;
}

export function DepartmentsPage() {
  const user = useAuthStore((state) => state.user);
  const selectedPlatformCompany = usePlatformCompanyStore((state) => state.selectedCompany);
  const platformCompanyId = user?.accessRole === 'PLATFORM_ADMIN' ? selectedPlatformCompany?.id : undefined;
  const platformNeedsCompany = user?.accessRole === 'PLATFORM_ADMIN' && !platformCompanyId;
  const [departments, setDepartments] = useState<DepartmentRecord[]>([]);
  const [catalogs, setCatalogs] = useState<DepartmentCatalogs>(emptyCatalogs);
  const [search, setSearch] = useState('');
  const [companyFilter, setCompanyFilter] = useState('');
  const [managerFilter, setManagerFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState<StatusFilter>('');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  const [total, setTotal] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [sortField, setSortField] = useState<SortField>('nome');
  const [ascending, setAscending] = useState(true);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [drawerError, setDrawerError] = useState<string | null>(null);
  const [reload, setReload] = useState(0);
  const [drawer, setDrawer] = useState<'create' | 'edit' | 'details' | null>(null);
  const [form, setForm] = useState<SaveDepartmentRequest>(emptyForm);
  const [details, setDetails] = useState<DepartmentDetails | null>(null);

  useEffect(() => {
    if (platformNeedsCompany) {
      setCatalogs(emptyCatalogs);
      setError(null);
      return;
    }
    const controller = new AbortController();
    getDepartmentCatalogs(platformCompanyId, controller.signal).then(setCatalogs).catch((caught) => {
      if (controller.signal.aborted) return;
      setError(errorMessage(caught, 'Não foi possível carregar os filtros.'));
    });
    return () => controller.abort();
  }, [reload, platformCompanyId, platformNeedsCompany]);

  useEffect(() => {
    if (user?.accessRole === 'PLATFORM_ADMIN') setCompanyFilter(platformCompanyId ?? '');
  }, [platformCompanyId, user?.accessRole]);

  useEffect(() => setPage(1), [search, companyFilter, managerFilter, statusFilter, pageSize]);

  useEffect(() => {
    if (platformNeedsCompany) {
      setDepartments([]);
      setTotal(0);
      setTotalPages(0);
      setLoading(false);
      setError(null);
      return;
    }
    const controller = new AbortController();
    const timer = window.setTimeout(() => {
      setLoading(true);
      setError(null);
      void listDepartments({
        nome: search.trim() || undefined,
        empresas: platformCompanyId ? [platformCompanyId] : companyFilter ? [companyFilter] : undefined,
        gerentes: managerFilter ? [managerFilter] : undefined,
        ativo: statusFilter === '' ? undefined : statusFilter === 'true',
        pagina: page - 1, tamanho: pageSize, ordenarPor: sortField, crescente: ascending,
      }, controller.signal).then((response) => {
        setDepartments(response.itens);
        setTotal(response.total);
        setTotalPages(response.totalPaginas);
      }).catch((caught) => {
        if (!(caught instanceof DOMException && caught.name === 'AbortError')) {
          setError(errorMessage(caught, 'Não foi possível carregar os departamentos.'));
        }
      }).finally(() => setLoading(false));
    }, 250);
    return () => { window.clearTimeout(timer); controller.abort(); };
  }, [search, companyFilter, managerFilter, statusFilter, page, pageSize, sortField, ascending, reload, platformCompanyId, platformNeedsCompany]);

  const eligibleManagers = useMemo(() => catalogs.gerentes.filter((manager) =>
    manager.empresaId === form.empresaId && manager.departamentoId === form.id,
  ), [catalogs.gerentes, form.empresaId, form.id]);

  if (!user) return null;

  function sort(field: SortField) {
    if (field === sortField) setAscending((value) => !value);
    else { setSortField(field); setAscending(true); }
  }

  function openCreate() {
    const company = catalogs.empresas.length === 1 ? catalogs.empresas[0] : null;
    setForm({ ...emptyForm, id: crypto.randomUUID(), empresaId: company?.id ?? '' });
    setDrawerError(null);
    setDrawer('create');
  }

  function openEdit(department: DepartmentRecord) {
    setForm({
      id: department.id, empresaId: department.empresaId, nome: department.nome,
      gerenteId: department.gerenteId ?? undefined, ativo: department.ativo,
    });
    setDrawerError(null);
    setDrawer('edit');
  }

  async function openDetails(department: DepartmentRecord) {
    setDrawerError(null);
    setDetails({ departamento: department, membros: [] });
    setDrawer('details');
    try {
      setDetails(await getDepartment(department.empresaId, department.id));
    } catch (caught) {
      setDrawerError(errorMessage(caught, 'Não foi possível carregar os detalhes.'));
    }
  }

  async function save(event: FormEvent) {
    event.preventDefault();
    setSaving(true);
    setDrawerError(null);
    try {
      if (drawer === 'create') await createDepartment({ ...form, gerenteId: undefined });
      else await updateDepartment(form.empresaId, form.id, form);
      setDrawer(null);
      setReload((value) => value + 1);
    } catch (caught) {
      setDrawerError(errorMessage(caught, 'Não foi possível salvar o departamento.'));
    } finally {
      setSaving(false);
    }
  }

  async function toggleStatus(department: DepartmentRecord) {
    setSaving(true);
    setError(null);
    try {
      await updateDepartmentStatus(department.empresaId, department.id, !department.ativo);
      setReload((value) => value + 1);
    } catch (caught) {
      setError(errorMessage(caught, 'Não foi possível alterar o status.'));
    } finally {
      setSaving(false);
    }
  }

  const visibleTotalPages = Math.max(1, totalPages);
  const hasFilters = Boolean(search || companyFilter || managerFilter || statusFilter);

  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-[1500px]">
        <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-start">
          <div>
            <p className="text-sm font-semibold text-maestro-teal">Administração</p>
            <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Departamentos</h1>
            <p className="mt-2 text-sm text-slate-500">Organize as áreas da empresa, seus responsáveis e colaboradores.</p>
          </div>
          <button type="button" onClick={openCreate} disabled={platformNeedsCompany} className="inline-flex h-11 items-center justify-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white shadow-sm hover:bg-[#df3500] disabled:cursor-not-allowed disabled:opacity-50">
            <Plus size={18} /> Cadastrar departamento
          </button>
        </div>

        {platformNeedsCompany && (
          <div role="status" className="mt-6 flex gap-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            <CircleAlert size={19} className="shrink-0" aria-hidden="true" />
            <p><strong>Selecione uma empresa em Análises.</strong> Depois disso, esta área mostrará somente os departamentos da empresa escolhida.</p>
          </div>
        )}

        <div className="mt-8 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="grid gap-3 border-b border-slate-200 p-4 lg:grid-cols-[minmax(260px,1fr)_220px_220px_160px_auto]">
            <label className="relative">
              <span className="sr-only">Pesquisar departamento</span>
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" size={18} />
              <input value={search} onChange={(event) => setSearch(event.target.value)} placeholder="Pesquisar por departamento" className="h-11 w-full rounded-lg border border-slate-300 pl-10 pr-3 text-sm outline-none focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15" />
            </label>
            <select aria-label="Filtrar por empresa" value={companyFilter} onChange={(event) => setCompanyFilter(event.target.value)} className={selectClass()} disabled={user.accessRole === 'PLATFORM_ADMIN'}><option value="">Todas as empresas</option>{catalogs.empresas.map((option) => <option key={option.id} value={option.id}>{option.nome}</option>)}</select>
            <select aria-label="Filtrar por gerente" value={managerFilter} onChange={(event) => setManagerFilter(event.target.value)} className={selectClass()}><option value="">Todos os gerentes</option>{catalogs.gerentes.map((option) => <option key={option.id} value={option.id}>{option.nome}</option>)}</select>
            <select aria-label="Filtrar por status" value={statusFilter} onChange={(event) => setStatusFilter(event.target.value as StatusFilter)} className={selectClass()}><option value="">Todos os status</option><option value="true">Ativos</option><option value="false">Inativos</option></select>
            {hasFilters && <button type="button" onClick={() => { setSearch(''); setCompanyFilter(user.accessRole === 'PLATFORM_ADMIN' ? platformCompanyId ?? '' : ''); setManagerFilter(''); setStatusFilter(''); }} className="px-2 text-sm font-semibold text-slate-500 hover:text-maestro-orange">Limpar filtros</button>}
          </div>

          {error && <div role="alert" className="m-4 flex gap-3 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"><CircleAlert size={18} />{error}</div>}

          <div className="overflow-x-auto">
            <table className="w-full min-w-[950px] border-collapse">
              <thead><tr className="border-b border-slate-200 bg-slate-50/70">
                <Sortable label="Departamento" field="nome" onSort={sort} />
                <Sortable label="Empresa" field="empresa" onSort={sort} />
                <Sortable label="Gerente principal" field="gerente" onSort={sort} />
                <Sortable label="Colaboradores" field="colaboradores" onSort={sort} />
                <Sortable label="Status" field="status" onSort={sort} />
                <th className="px-5 py-3.5 text-right text-xs font-semibold uppercase tracking-wide text-slate-500">Ações</th>
              </tr></thead>
              <tbody className={loading ? 'opacity-45' : ''}>{departments.map((department) => (
                <tr key={`${department.empresaId}-${department.id}`} className="border-b border-slate-100 last:border-0 hover:bg-slate-50/70">
                  <td className="px-5 py-4"><button type="button" onClick={() => void openDetails(department)} className="flex items-center gap-3 text-left"><span className="rounded-lg bg-maestro-teal/10 p-2 text-maestro-teal"><Building2 size={18} /></span><span><span className="block text-sm font-semibold text-maestro-navy">{department.nome}</span><span className="text-xs text-slate-400">{department.id}</span></span></button></td>
                  <td className="px-5 py-4 text-sm text-slate-600">{department.empresaNome}</td>
                  <td className="px-5 py-4 text-sm"><span className="block font-medium text-slate-700">{department.gerenteNome ?? 'Sem gerente'}</span>{department.gerenteEmail && <span className="text-xs text-slate-400">{department.gerenteEmail}</span>}</td>
                  <td className="px-5 py-4"><span className="inline-flex items-center gap-2 text-sm text-slate-600"><UsersRound size={17} /> {department.colaboradoresAtivos}</span></td>
                  <td className="px-5 py-4"><StatusBadge active={department.ativo} /></td>
                  <td className="px-5 py-4"><div className="flex justify-end gap-1"><IconButton label={`Ver detalhes de ${department.nome}`} onClick={() => void openDetails(department)} icon={<Eye size={18} />} /><IconButton label={`Editar ${department.nome}`} onClick={() => openEdit(department)} icon={<Pencil size={18} />} /><IconButton label={`${department.ativo ? 'Desativar' : 'Ativar'} ${department.nome}`} onClick={() => void toggleStatus(department)} icon={<Power size={18} />} danger={department.ativo} disabled={saving} /></div></td>
                </tr>
              ))}</tbody>
            </table>
            {loading && !departments.length && <div className="flex justify-center gap-2 px-6 py-16 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={20} /> Carregando departamentos...</div>}
            {!loading && !departments.length && !error && <div className="flex flex-col items-center px-6 py-16 text-center"><Building2 className="text-slate-300" size={36} /><h2 className="mt-4 font-semibold text-maestro-navy">Nenhum departamento encontrado</h2><p className="mt-1 text-sm text-slate-500">Ajuste os filtros ou cadastre o primeiro departamento.</p></div>}
          </div>

          <div className="flex flex-col items-center justify-between gap-3 border-t border-slate-200 px-5 py-4 sm:flex-row"><p className="text-sm text-slate-500">Mostrando {total ? (page - 1) * pageSize + 1 : 0}–{Math.min(page * pageSize, total)} de {total}</p><div className="flex items-center gap-3"><label className="text-sm text-slate-500">Por página <select value={pageSize} onChange={(event) => setPageSize(Number(event.target.value))} className="ml-1 rounded-md border border-slate-300 bg-white px-2 py-1.5"><option>20</option><option>50</option><option>100</option></select></label><button aria-label="Página anterior" disabled={page === 1} onClick={() => setPage((value) => value - 1)} className="rounded-md border border-slate-300 p-1.5 disabled:opacity-40"><ChevronLeft size={17} /></button><span className="text-sm text-slate-600">{page} de {visibleTotalPages}</span><button aria-label="Próxima página" disabled={page === visibleTotalPages} onClick={() => setPage((value) => value + 1)} className="rounded-md border border-slate-300 p-1.5 disabled:opacity-40"><ChevronRight size={17} /></button></div></div>
        </div>
      </section>

      {drawer && <DepartmentDrawer mode={drawer} form={form} details={details} catalogs={catalogs} eligibleManagers={eligibleManagers} error={drawerError} saving={saving} onChange={setForm} onClose={() => setDrawer(null)} onEdit={() => details && openEdit(details.departamento)} onSubmit={save} />}
    </AppShell>
  );
}

function Sortable({ label, field, onSort }: { label: string; field: SortField; onSort: (field: SortField) => void }) {
  return <th className="px-5 py-3.5 text-left text-xs font-semibold uppercase tracking-wide text-slate-500"><button type="button" onClick={() => onSort(field)} className="inline-flex items-center gap-1.5 hover:text-maestro-teal">{label}<ChevronsUpDown size={14} /></button></th>;
}

function StatusBadge({ active }: { active: boolean }) {
  return <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${active ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'}`}><span className={`h-1.5 w-1.5 rounded-full ${active ? 'bg-emerald-500' : 'bg-slate-400'}`} />{active ? 'Ativo' : 'Inativo'}</span>;
}

function IconButton({ label, icon, onClick, danger, disabled }: { label: string; icon: React.ReactNode; onClick: () => void; danger?: boolean; disabled?: boolean }) {
  return <button type="button" aria-label={label} title={label} disabled={disabled} onClick={onClick} className={`rounded-lg p-2 transition disabled:opacity-40 ${danger ? 'text-slate-400 hover:bg-red-50 hover:text-red-600' : 'text-slate-400 hover:bg-slate-100 hover:text-maestro-teal'}`}>{icon}</button>;
}

function DepartmentDrawer({ mode, form, details, catalogs, eligibleManagers, error, saving, onChange, onClose, onEdit, onSubmit }: {
  mode: 'create' | 'edit' | 'details'; form: SaveDepartmentRequest; details: DepartmentDetails | null;
  catalogs: DepartmentCatalogs; eligibleManagers: DepartmentCatalogs['gerentes']; error: string | null;
  saving: boolean; onChange: (value: SaveDepartmentRequest) => void; onClose: () => void;
  onEdit: () => void; onSubmit: (event: FormEvent) => void;
}) {
  useModalFocus(onClose);
  const title = mode === 'create' ? 'Cadastrar departamento' : mode === 'edit' ? 'Editar departamento' : 'Detalhes do departamento';
  const update = (field: keyof SaveDepartmentRequest, value: string | boolean | undefined) => onChange({ ...form, [field]: value });
  return <div className="fixed inset-0 z-50"><button type="button" aria-label="Fechar painel" onClick={onClose} className="absolute inset-0 bg-maestro-navy/35" /><aside role="dialog" aria-modal="true" aria-label={title} className="absolute inset-y-0 right-0 flex w-full max-w-xl flex-col bg-white shadow-2xl"><header className="flex items-start justify-between border-b border-slate-200 px-6 py-5"><div><p className="text-xs font-semibold uppercase tracking-wider text-maestro-teal">Departamentos</p><h2 className="mt-1 font-poppins text-xl font-semibold text-maestro-navy">{title}</h2></div><button type="button" aria-label="Fechar" onClick={onClose} className="rounded-lg p-2 text-slate-400 hover:bg-slate-100"><X size={20} /></button></header>{error && <div role="alert" className="mx-6 mt-5 flex gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"><CircleAlert size={18} />{error}</div>}{mode === 'details' ? <DepartmentDetailsView details={details} /> : <form onSubmit={onSubmit} className="flex min-h-0 flex-1 flex-col"><div className="flex-1 space-y-5 overflow-y-auto p-6"><Field label="Nome do departamento"><input required maxLength={150} value={form.nome} onChange={(event) => update('nome', event.target.value)} className={fieldClass()} /></Field><Field label="Empresa"><select required disabled={mode === 'edit'} value={form.empresaId} onChange={(event) => update('empresaId', event.target.value)} className={fieldClass()}><option value="">Selecione</option>{catalogs.empresas.map((company) => <option key={company.id} value={company.id}>{company.nome}</option>)}</select></Field><Field label="Gerente principal"><select disabled={mode === 'create'} value={form.gerenteId ?? ''} onChange={(event) => update('gerenteId', event.target.value || undefined)} className={fieldClass()}><option value="">Sem gerente</option>{eligibleManagers.map((manager) => <option key={manager.id} value={manager.id}>{manager.nome}</option>)}</select></Field>{mode === 'create' && <p className="rounded-lg bg-sky-50 p-3 text-xs leading-5 text-sky-800">O gerente poderá ser definido depois que uma pessoa com perfil Gerente estiver vinculada a este departamento.</p>}{mode === 'edit' && !eligibleManagers.length && <p className="rounded-lg bg-amber-50 p-3 text-xs leading-5 text-amber-800">Não há gerentes ativos vinculados a este departamento.</p>}<Field label="Status"><select value={String(form.ativo)} onChange={(event) => update('ativo', event.target.value === 'true')} className={fieldClass()}><option value="true">Ativo</option><option value="false">Inativo</option></select></Field><Field label="Identificador"><input disabled value={form.id} className={fieldClass()} /></Field></div><footer className="flex justify-end gap-3 border-t border-slate-200 px-6 py-4"><button type="button" onClick={onClose} className="h-11 rounded-lg border border-slate-300 px-5 text-sm font-semibold text-slate-600">Cancelar</button><button disabled={saving} type="submit" className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white disabled:opacity-60">{saving && <LoaderCircle className="animate-spin" size={17} />}{mode === 'create' ? 'Cadastrar departamento' : 'Salvar alterações'}</button></footer></form>}{mode === 'details' && <footer className="flex justify-end gap-3 border-t border-slate-200 px-6 py-4"><button type="button" onClick={onClose} className="h-11 rounded-lg border border-slate-300 px-5 text-sm font-semibold text-slate-600">Fechar</button><button type="button" onClick={onEdit} className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white"><Pencil size={17} /> Editar</button></footer>}</aside></div>;
}

function DepartmentDetailsView({ details }: { details: DepartmentDetails | null }) {
  if (!details) return <div className="flex flex-1 items-center justify-center"><LoaderCircle className="animate-spin text-maestro-teal" /></div>;
  const department = details.departamento;
  return <div className="flex-1 overflow-y-auto p-6"><div className="rounded-xl bg-slate-50 p-4"><div className="flex items-start gap-3"><span className="rounded-lg bg-maestro-teal/10 p-2 text-maestro-teal"><Building2 /></span><div><h3 className="font-semibold text-maestro-navy">{department.nome}</h3><p className="text-sm text-slate-500">{department.empresaNome}</p></div><span className="ml-auto"><StatusBadge active={department.ativo} /></span></div></div><section className="mt-7"><h3 className="border-b border-slate-200 pb-2 text-sm font-semibold text-maestro-navy">Responsável</h3><div className="mt-4 flex items-center gap-3"><span className="rounded-full bg-slate-100 p-2 text-slate-500"><UserRound size={19} /></span><div><p className="text-sm font-medium text-slate-700">{department.gerenteNome ?? 'Sem gerente principal'}</p>{department.gerenteEmail && <p className="text-xs text-slate-400">{department.gerenteEmail}</p>}</div></div></section><section className="mt-7"><div className="flex items-center justify-between border-b border-slate-200 pb-2"><h3 className="text-sm font-semibold text-maestro-navy">Pessoas vinculadas</h3><span className="text-xs text-slate-400">{department.colaboradoresAtivos} ativas</span></div><div className="mt-3 space-y-2">{details.membros.map((member) => <div key={member.id} className="flex items-center gap-3 rounded-lg border border-slate-100 p-3"><span className="flex h-9 w-9 items-center justify-center rounded-full bg-maestro-teal/10 text-xs font-bold text-maestro-teal">{member.nome.slice(0, 1).toUpperCase()}</span><div className="min-w-0"><p className="truncate text-sm font-medium text-slate-700">{member.nome}</p><p className="truncate text-xs text-slate-400">{member.cargo} · {member.senioridade}</p></div><span className={`ml-auto h-2 w-2 rounded-full ${member.ativo ? 'bg-emerald-500' : 'bg-slate-300'}`} /></div>)}{!details.membros.length && <p className="py-6 text-center text-sm text-slate-400">Nenhuma pessoa vinculada.</p>}</div></section></div>;
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return <label className="block text-sm font-medium text-slate-600">{label}{children}</label>;
}

function fieldClass() { return 'mt-1.5 h-11 w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-maestro-navy outline-none focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15 disabled:bg-slate-100 disabled:text-slate-500'; }
function selectClass() { return 'h-11 rounded-lg border border-slate-300 bg-white px-3 text-sm text-slate-600 outline-none focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15'; }
