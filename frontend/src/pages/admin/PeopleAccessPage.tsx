import {
  Check,
  CircleAlert,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronsUpDown,
  Eye,
  Filter,
  KeyRound,
  LoaderCircle,
  MoreHorizontal,
  Pencil,
  Plus,
  Search,
  SlidersHorizontal,
  UserCheck,
  UserX,
  X,
} from 'lucide-react';
import { FormEvent, useEffect, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { AppShell } from '../../components/layout/AppShell';
import { useModalFocus } from '../../hooks/useModalFocus';
import { ApiError } from '../../services/api';
import {
  createPerson,
  getPeopleCatalogs,
  listPeople,
  resetPersonPassword,
  updatePerson,
  promotePersonToManager,
  demoteManagerToCollaborator,
  updatePersonStatus,
  type BackendAccessProfile,
  type CatalogOption,
  type PeopleCatalogs,
  type PersonRecord,
  type SavePersonRequest,
} from '../../services/people';
import { useAuthStore } from '../../store/authStore';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';

type AccessProfile = 'Administrador' | 'Gerente' | 'Colaborador';
type PersonStatus = 'Ativo' | 'Inativo';
type FilterField = 'profile' | 'department' | 'jobTitle' | 'status';

interface Person {
  id: string;
  companyId: string;
  companyName: string;
  name: string;
  email: string;
  profile: AccessProfile;
  department: string;
  departmentId: string;
  jobTitle: string;
  jobTitleId: string;
  status: PersonStatus;
  seniority: string;
  hireDate: string;
  costCenter: string;
}

interface FilterState {
  profile: string[];
  department: string[];
  jobTitle: string[];
  status: string[];
}

const emptyFilters: FilterState = { profile: [], department: [], jobTitle: [], status: [] };
const filterLabels: Record<FilterField, string> = {
  profile: 'Perfil de acesso',
  department: 'Departamento',
  jobTitle: 'Cargo',
  status: 'Status',
};

const blankPerson: Person = {
  id: '', companyId: '', companyName: '', name: '', email: '', profile: 'Colaborador',
  department: '', departmentId: '', jobTitle: '', jobTitleId: '',
  status: 'Ativo', seniority: '', hireDate: '', costCenter: '',
};

const emptyCatalogs: PeopleCatalogs = { empresas: [], departamentos: [], cargos: [] };
const profileToBackend: Record<AccessProfile, BackendAccessProfile> = {
  Administrador: 'TENANT_ADMIN', Gerente: 'MANAGER', Colaborador: 'COLLABORATOR',
};

function profileFromBackend(profile: BackendAccessProfile): AccessProfile {
  if (profile === 'TENANT_ADMIN') return 'Administrador';
  if (profile === 'MANAGER') return 'Gerente';
  return 'Colaborador';
}

function seniorityFromBackend(value: string) {
  const normalized = normalize(value);
  if (normalized === 'junior') return 'Júnior';
  if (normalized === 'pleno') return 'Pleno';
  if (normalized === 'senior') return 'Sênior';
  return '';
}

function personFromApi(record: PersonRecord): Person {
  return {
    id: record.id,
    companyId: record.empresaId,
    companyName: record.empresaNome,
    name: record.nomeCompleto,
    email: record.email,
    profile: profileFromBackend(record.perfil),
    department: record.departamentoNome,
    departmentId: record.departamentoId,
    jobTitle: record.cargoNome,
    jobTitleId: record.cargoId ?? '',
    status: record.ativo ? 'Ativo' : 'Inativo',
    seniority: seniorityFromBackend(record.senioridade),
    hireDate: record.dataContratacao,
    costCenter: record.centroCusto ?? '',
  };
}

function normalize(value: string) {
  return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLocaleLowerCase('pt-BR');
}

function initials(name: string) {
  return name.split(/\s+/).slice(0, 2).map((part) => part[0]).join('').toUpperCase();
}

function unique(values: string[]) {
  return [...new Set(values)].sort((a, b) => a.localeCompare(b, 'pt-BR'));
}

function fieldClass() {
  return 'mt-1.5 h-11 w-full rounded-lg border border-slate-300 bg-white px-3 text-sm text-maestro-navy outline-none transition focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15';
}

export function PeopleAccessPage() {
  const user = useAuthStore((state) => state.user);
  const selectedPlatformCompany = usePlatformCompanyStore((state) => state.selectedCompany);
  const platformCompanyId = user?.accessRole === 'PLATFORM_ADMIN' ? selectedPlatformCompany?.id : undefined;
  const platformNeedsCompany = user?.accessRole === 'PLATFORM_ADMIN' && !platformCompanyId;
  const [people, setPeople] = useState<Person[]>([]);
  const [catalogs, setCatalogs] = useState<PeopleCatalogs>(emptyCatalogs);
  const [totalPeople, setTotalPeople] = useState(0);
  const [totalPagesFromApi, setTotalPagesFromApi] = useState(0);
  const [isLoading, setIsLoading] = useState(true);
  const [isSaving, setIsSaving] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [reloadKey, setReloadKey] = useState(0);
  const [searchTerm, setSearchTerm] = useState('');
  const [filters, setFilters] = useState<FilterState>(emptyFilters);
  const [isFilterOpen, setIsFilterOpen] = useState(false);
  const [activeFilter, setActiveFilter] = useState<FilterField>('profile');
  const [filterSearch, setFilterSearch] = useState('');
  const [openMenuId, setOpenMenuId] = useState<string | null>(null);
  const [actionMenuPosition, setActionMenuPosition] = useState<{ top: number; left: number } | null>(null);
  const [drawer, setDrawer] = useState<'create' | 'edit' | 'details' | null>(null);
  const [selectedPerson, setSelectedPerson] = useState<Person | null>(null);
  const [form, setForm] = useState<Person>(blankPerson);
  const [confirmPerson, setConfirmPerson] = useState<Person | null>(null);
  const [temporaryPassword, setTemporaryPassword] = useState<string | null>(null);
  const [sortField, setSortField] = useState<keyof Pick<Person, 'name' | 'profile' | 'department' | 'jobTitle' | 'status'>>('name');
  const [sortAscending, setSortAscending] = useState(true);
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(20);
  const filterRef = useRef<HTMLDivElement>(null);

  const filterOptions = useMemo(() => ({
    profile: ['Administrador', 'Gerente', 'Colaborador'],
    department: unique(catalogs.departamentos.map((option) => option.nome)),
    jobTitle: unique(catalogs.cargos.map((option) => option.nome)),
    status: ['Ativo', 'Inativo'],
  }), [catalogs]);

  const activeFilterCount = (Object.keys(filters) as FilterField[])
    .filter((field) => filters[field].length > 0).length;

  const totalPages = Math.max(1, totalPagesFromApi);
  const visiblePeople = people;

  useEffect(() => setPage(1), [searchTerm, filters, pageSize]);
  useEffect(() => {
    if (user?.accessRole !== 'PLATFORM_ADMIN') return;
    setSearchTerm('');
    setFilters(emptyFilters);
    setPage(1);
  }, [platformCompanyId, user?.accessRole]);
  useEffect(() => {
    if (platformNeedsCompany) {
      setCatalogs(emptyCatalogs);
      setError(null);
      return;
    }
    const controller = new AbortController();
    getPeopleCatalogs(controller.signal, platformCompanyId).then(setCatalogs).catch((caught) => {
      if (controller.signal.aborted) return;
      setError(caught instanceof ApiError ? caught.message : 'Não foi possível carregar os filtros.');
    });
    return () => controller.abort();
  }, [platformCompanyId, platformNeedsCompany]);
  useEffect(() => {
    if (platformNeedsCompany) {
      setPeople([]);
      setTotalPeople(0);
      setTotalPagesFromApi(0);
      setIsLoading(false);
      setError(null);
      return;
    }
    const controller = new AbortController();
    const timer = window.setTimeout(() => {
      setIsLoading(true);
      setError(null);
      const selectedStatus = filters.status.length === 1 ? filters.status[0] === 'Ativo' : undefined;
      const selectedDepartments = catalogs.departamentos
        .filter((option) => filters.department.includes(option.nome)).map((option) => option.id);
      const selectedJobs = catalogs.cargos
        .filter((option) => filters.jobTitle.includes(option.nome)).map((option) => option.id);
      const selectedProfiles = filters.profile.flatMap((profile) =>
        profile === 'Colaborador'
          ? ['COLLABORATOR', 'TENANT_USER'] as BackendAccessProfile[]
          : [profileToBackend[profile as AccessProfile]],
      );
      const sortMap = { name: 'nome', profile: 'perfil', department: 'departamento', jobTitle: 'cargo', status: 'status' } as const;
      void listPeople({
        nome: searchTerm.trim() || undefined,
        empresas: platformCompanyId ? [platformCompanyId] : undefined,
        perfis: selectedProfiles,
        departamentos: selectedDepartments,
        cargos: selectedJobs,
        ativo: selectedStatus,
        pagina: page - 1,
        tamanho: pageSize,
        ordenarPor: sortMap[sortField],
        crescente: sortAscending,
      }, controller.signal).then((response) => {
        setPeople(response.itens.map(personFromApi));
        setTotalPeople(response.total);
        setTotalPagesFromApi(response.totalPaginas);
      }).catch((caught) => {
        if (!(caught instanceof DOMException && caught.name === 'AbortError')) {
          setError(caught instanceof ApiError ? caught.message : 'Não foi possível carregar as pessoas.');
        }
      }).finally(() => setIsLoading(false));
    }, 250);
    return () => { window.clearTimeout(timer); controller.abort(); };
  }, [searchTerm, filters, page, pageSize, sortField, sortAscending, catalogs, reloadKey, platformCompanyId, platformNeedsCompany]);
  useEffect(() => {
    function closeFilter(event: MouseEvent) {
      if (filterRef.current && !filterRef.current.contains(event.target as Node)) setIsFilterOpen(false);
    }
    document.addEventListener('mousedown', closeFilter);
    return () => document.removeEventListener('mousedown', closeFilter);
  }, []);
  useEffect(() => {
    if (!openMenuId) return;
    function closeActionMenu(event: MouseEvent) {
      const target = event.target;
      if (target instanceof Element && !target.closest('[data-action-menu]')) {
        setOpenMenuId(null);
        setActionMenuPosition(null);
      }
    }
    function closeOnViewportChange() {
      setOpenMenuId(null);
      setActionMenuPosition(null);
    }
    document.addEventListener('mousedown', closeActionMenu);
    window.addEventListener('resize', closeOnViewportChange);
    window.addEventListener('scroll', closeOnViewportChange, true);
    return () => {
      document.removeEventListener('mousedown', closeActionMenu);
      window.removeEventListener('resize', closeOnViewportChange);
      window.removeEventListener('scroll', closeOnViewportChange, true);
    };
  }, [openMenuId]);

  if (!user) return null;

  function toggleFilterOption(field: FilterField, option: string) {
    setFilters((current) => ({
      ...current,
      [field]: current[field].includes(option)
        ? current[field].filter((value) => value !== option)
        : [...current[field], option],
    }));
  }

  function clearAllFilters() {
    setFilters(emptyFilters);
    setSearchTerm('');
    setFilterSearch('');
  }

  function openCreate() {
    const company = catalogs.empresas.length === 1 ? catalogs.empresas[0] : null;
    setForm({
      ...blankPerson,
      id: crypto.randomUUID(),
      companyId: company?.id ?? '',
      companyName: company?.nome ?? '',
    });
    setSelectedPerson(null);
    setDrawer('create');
  }

  function openPerson(person: Person, mode: 'edit' | 'details') {
    setSelectedPerson(person);
    setForm({ ...person });
    setOpenMenuId(null);
    setDrawer(mode);
  }

  function requestFromPerson(person: Person, password: string): SavePersonRequest {
    return {
      id: person.id,
      empresaId: person.companyId,
      departamentoId: person.departmentId,
      cargoId: person.jobTitleId,
      senioridade: person.seniority,
      dataContratacao: person.hireDate,
      centroCusto: person.costCenter,
      nomeCompleto: person.name,
      email: person.email,
      senha: password || undefined,
      perfil: profileToBackend[person.profile],
      ativo: person.status === 'Ativo',
    };
  }

  function generateTemporaryPassword() {
    const bytes = new Uint8Array(8);
    crypto.getRandomValues(bytes);
    return `Maestro@${Array.from(bytes, (byte) => byte.toString(36)).join('').slice(0, 10).toUpperCase()}`;
  }

  async function savePerson(event: FormEvent) {
    event.preventDefault();
    setIsSaving(true);
    setError(null);
    try {
      if (drawer === 'create') {
        const password = generateTemporaryPassword();
        await createPerson(requestFromPerson(form, password));
        setTemporaryPassword(password);
        setSelectedPerson(form);
        setDrawer(null);
      } else {
        const previousProfile = selectedPerson?.profile;
        const promoting = previousProfile === 'Colaborador' && form.profile === 'Gerente';
        const demoting = previousProfile === 'Gerente' && form.profile === 'Colaborador';
        const profileForGenericUpdate: AccessProfile = promoting
          ? 'Colaborador'
          : demoting ? 'Gerente' : form.profile;
        await updatePerson(form.companyId, form.id, requestFromPerson({
          ...form,
          profile: profileForGenericUpdate,
        }, ''));
        if (promoting) {
          await promotePersonToManager(form.companyId, form.id);
        } else if (demoting) {
          await demoteManagerToCollaborator(form.companyId, form.id);
        }
        setSelectedPerson({ ...form });
        setDrawer('details');
      }
      setReloadKey((value) => value + 1);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Não foi possível salvar a pessoa.');
    } finally {
      setIsSaving(false);
    }
  }

  async function toggleStatus(person: Person) {
    const status: PersonStatus = person.status === 'Ativo' ? 'Inativo' : 'Ativo';
    setIsSaving(true);
    try {
      await updatePersonStatus(person.companyId, person.id, status === 'Ativo');
      setConfirmPerson(null);
      setOpenMenuId(null);
      setReloadKey((value) => value + 1);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Não foi possível alterar o status.');
    } finally {
      setIsSaving(false);
    }
  }

  async function resetPassword(person: Person) {
    const password = generateTemporaryPassword();
    setIsSaving(true);
    try {
      await resetPersonPassword(person.companyId, person.id, password);
      setTemporaryPassword(password);
      setOpenMenuId(null);
      setSelectedPerson(person);
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Não foi possível redefinir a senha.');
    } finally {
      setIsSaving(false);
    }
  }

  function sortBy(field: typeof sortField) {
    if (field === sortField) setSortAscending((value) => !value);
    else { setSortField(field); setSortAscending(true); }
  }

  function toggleActionMenu(personId: string, button: HTMLButtonElement) {
    if (openMenuId === personId) {
      setOpenMenuId(null);
      setActionMenuPosition(null);
      return;
    }
    const rect = button.getBoundingClientRect();
    const menuWidth = 208;
    const estimatedMenuHeight = 210;
    const margin = 12;
    const left = Math.min(
      Math.max(margin, rect.right - menuWidth),
      window.innerWidth - menuWidth - margin,
    );
    const fitsBelow = rect.bottom + estimatedMenuHeight + 8 <= window.innerHeight - margin;
    const top = fitsBelow
      ? rect.bottom + 8
      : Math.max(margin, rect.top - estimatedMenuHeight - 8);
    setActionMenuPosition({ top, left });
    setOpenMenuId(personId);
  }

  const hasFilters = Boolean(searchTerm || activeFilterCount);
  const optionSearch = normalize(filterSearch);
  const shownOptions = filterOptions[activeFilter].filter((option) => normalize(option).includes(optionSearch));

  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-[1500px]">
        <div className="flex flex-col justify-between gap-5 sm:flex-row sm:items-start">
          <div>
            <p className="text-sm font-semibold text-maestro-teal">Administração</p>
            <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Pessoas e acessos</h1>
            <p className="mt-2 text-sm text-slate-500">Gerencie quem faz parte da organização e como cada pessoa acessa a plataforma.</p>
          </div>
          <button type="button" onClick={openCreate} disabled={platformNeedsCompany} className="inline-flex h-11 shrink-0 items-center justify-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white shadow-sm transition hover:bg-[#df3500] focus:outline-none focus:ring-2 focus:ring-maestro-orange/30 disabled:cursor-not-allowed disabled:opacity-50">
            <Plus size={18} /> Cadastrar pessoa
          </button>
        </div>

        {platformNeedsCompany && (
          <div role="status" className="mt-6 flex gap-3 rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-900">
            <CircleAlert size={19} className="shrink-0" aria-hidden="true" />
            <p><strong>Selecione uma empresa em Análises.</strong> Depois disso, esta área mostrará somente as pessoas da empresa escolhida.</p>
          </div>
        )}

        <div className="mt-8 rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="flex flex-col gap-3 border-b border-slate-200 p-4 lg:flex-row lg:items-center">
            <div className="relative w-full lg:max-w-sm">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" size={19} />
              <input aria-label="Pesquisar por nome" value={searchTerm} onChange={(event) => setSearchTerm(event.target.value)} placeholder="Pesquisar por nome" className="h-11 w-full rounded-lg border border-slate-300 bg-white pl-10 pr-10 text-sm outline-none transition placeholder:text-slate-400 focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15" />
              {searchTerm && <button type="button" aria-label="Limpar pesquisa" onClick={() => setSearchTerm('')} className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700"><X size={17} /></button>}
            </div>

            <div ref={filterRef} className="relative">
              <button type="button" aria-expanded={isFilterOpen} onClick={() => setIsFilterOpen((value) => !value)} className={`inline-flex h-11 items-center gap-2 rounded-lg border px-4 text-sm font-semibold transition ${isFilterOpen || activeFilterCount ? 'border-maestro-teal bg-maestro-teal/5 text-maestro-teal' : 'border-slate-300 bg-white text-slate-700 hover:bg-slate-50'}`}>
                <Filter size={18} /> Filtros
                {activeFilterCount > 0 && <span className="rounded bg-maestro-teal px-2 py-0.5 text-xs text-white">{activeFilterCount}</span>}
                <ChevronDown size={16} />
              </button>
              {isFilterOpen && (
                <div className="absolute left-0 top-12 z-30 flex w-[min(660px,calc(100vw-3rem))] flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-2xl sm:flex-row">
                  <div className="w-full shrink-0 border-b border-slate-200 p-2 sm:w-52 sm:border-b-0 sm:border-r">
                    {(Object.keys(filterLabels) as FilterField[]).map((field) => (
                      <button key={field} type="button" onClick={() => { setActiveFilter(field); setFilterSearch(''); }} className={`flex w-full items-center justify-between rounded-lg px-3 py-3 text-left text-sm transition ${activeFilter === field ? 'bg-maestro-teal/10 font-semibold text-maestro-teal' : 'text-slate-600 hover:bg-slate-50'}`}>
                        {filterLabels[field]}
                        {filters[field].length > 0 && <span className="rounded bg-maestro-teal/15 px-2 py-0.5 text-xs font-semibold text-maestro-teal">{filters[field].length}</span>}
                      </button>
                    ))}
                  </div>
                  <div className="min-w-0 flex-1 p-4">
                    <p className="mb-3 text-sm font-semibold text-maestro-navy">{filterLabels[activeFilter]}</p>
                    <div className="relative">
                      <Search className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400" size={17} />
                      <input value={filterSearch} onChange={(event) => setFilterSearch(event.target.value)} placeholder="Pesquisar opções" className="h-10 w-full rounded-lg border border-slate-300 pl-9 pr-3 text-sm outline-none focus:border-maestro-teal focus:ring-2 focus:ring-maestro-teal/15" />
                    </div>
                    <div className="mt-3 max-h-64 space-y-1 overflow-y-auto">
                      {shownOptions.map((option) => {
                        const checked = filters[activeFilter].includes(option);
                        return <label key={option} className="flex cursor-pointer items-center gap-3 rounded-lg px-2 py-2.5 text-sm text-slate-700 hover:bg-slate-50"><input type="checkbox" checked={checked} onChange={() => toggleFilterOption(activeFilter, option)} className="sr-only" /><span className={`flex h-5 w-5 items-center justify-center rounded border ${checked ? 'border-maestro-teal bg-maestro-teal text-white' : 'border-slate-300 bg-white'}`}>{checked && <Check size={14} />}</span>{option}</label>;
                      })}
                      {!shownOptions.length && <p className="px-2 py-6 text-center text-sm text-slate-400">Nenhuma opção encontrada.</p>}
                    </div>
                  </div>
                </div>
              )}
            </div>

            {hasFilters && <button type="button" onClick={clearAllFilters} className="h-11 px-2 text-left text-sm font-semibold text-slate-500 hover:text-maestro-orange">Limpar filtros</button>}
            <p className="ml-auto text-sm text-slate-500">{totalPeople} {totalPeople === 1 ? 'pessoa encontrada' : 'pessoas encontradas'}</p>
          </div>

          {error && <div role="alert" className="mx-4 mt-4 flex items-start gap-3 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-700"><CircleAlert className="mt-0.5 shrink-0" size={17} /><span>{error}</span><button type="button" onClick={() => setReloadKey((value) => value + 1)} className="ml-auto shrink-0 font-semibold hover:underline">Tentar novamente</button></div>}

          {activeFilterCount > 0 && <div className="flex flex-wrap gap-2 border-b border-slate-200 px-4 py-3">{(Object.keys(filters) as FilterField[]).filter((field) => filters[field].length).map((field) => <button key={field} type="button" onClick={() => setFilters((current) => ({ ...current, [field]: [] }))} className="inline-flex items-center gap-2 rounded-full bg-maestro-teal/10 px-3 py-1.5 text-xs font-semibold text-maestro-teal">{filterLabels[field]}: {filters[field].slice(0, 1).join('')}{filters[field].length > 1 ? ` +${filters[field].length - 1}` : ''}<X size={14} /></button>)}</div>}

          <div className="overflow-x-auto">
            <table className="w-full min-w-[900px] border-collapse">
              <thead><tr className="border-b border-slate-200 bg-slate-50/70">{([['name', 'Nome'], ['profile', 'Perfil de acesso'], ['department', 'Departamento'], ['jobTitle', 'Cargo'], ['status', 'Status']] as const).map(([field, label]) => <th key={field} className="px-5 py-3.5 text-left text-xs font-semibold uppercase tracking-wide text-slate-500"><button type="button" onClick={() => sortBy(field)} className="inline-flex items-center gap-1.5 hover:text-maestro-teal">{label}<ChevronsUpDown size={14} /></button></th>)}<th className="w-20 px-5 py-3.5 text-right text-xs font-semibold uppercase tracking-wide text-slate-500">Ações</th></tr></thead>
              <tbody className={isLoading ? 'opacity-45' : ''}>
                {visiblePeople.map((person) => <tr key={person.id} className="border-b border-slate-100 transition last:border-0 hover:bg-slate-50/80">
                  <td className="px-5 py-4"><button type="button" onClick={() => openPerson(person, 'details')} className="flex items-center gap-3 text-left"><span className="flex h-9 w-9 items-center justify-center rounded-full bg-maestro-teal/10 text-xs font-bold text-maestro-teal">{initials(person.name)}</span><span><span className="block text-sm font-semibold text-maestro-navy hover:text-maestro-teal">{person.name}</span><span className="block text-xs text-slate-400">{person.email}</span></span></button></td>
                  <td className="px-5 py-4 text-sm text-slate-600">{person.profile}</td><td className="px-5 py-4 text-sm text-slate-600">{person.department}</td><td className="px-5 py-4 text-sm text-slate-600">{person.jobTitle}</td>
                  <td className="px-5 py-4"><span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${person.status === 'Ativo' ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-100 text-slate-500'}`}><span className={`h-1.5 w-1.5 rounded-full ${person.status === 'Ativo' ? 'bg-emerald-500' : 'bg-slate-400'}`} />{person.status}</span></td>
                  <td className="px-5 py-4 text-right"><button data-action-menu type="button" aria-label={`Ações de ${person.name}`} aria-expanded={openMenuId === person.id} onClick={(event) => toggleActionMenu(person.id, event.currentTarget)} className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 hover:text-maestro-navy"><MoreHorizontal size={19} /></button>{openMenuId === person.id && actionMenuPosition && createPortal(<div data-action-menu className="fixed z-[70] w-52 overflow-y-auto rounded-xl border border-slate-200 bg-white p-1.5 text-left shadow-xl" style={{ top: actionMenuPosition.top, left: actionMenuPosition.left, maxHeight: 'calc(100vh - 24px)' }}><Action icon={Eye} label="Ver detalhes" onClick={() => openPerson(person, 'details')} /><Action icon={Pencil} label="Editar" onClick={() => openPerson(person, 'edit')} /><Action icon={KeyRound} label="Redefinir senha" onClick={() => resetPassword(person)} /><div className="my-1 border-t border-slate-100" /><Action icon={person.status === 'Ativo' ? UserX : UserCheck} label={person.status === 'Ativo' ? 'Desativar' : 'Ativar'} danger={person.status === 'Ativo'} onClick={() => { setConfirmPerson(person); setOpenMenuId(null); setActionMenuPosition(null); }} /></div>, document.body)}</td>
                </tr>)}
              </tbody>
            </table>
            {isLoading && !visiblePeople.length && <div className="flex items-center justify-center gap-2 px-6 py-16 text-sm text-slate-500"><LoaderCircle className="animate-spin" size={20} /> Carregando pessoas...</div>}
            {!isLoading && !visiblePeople.length && !error && <div className="flex flex-col items-center px-6 py-16 text-center"><span className="rounded-full bg-slate-100 p-4 text-slate-400"><SlidersHorizontal size={28} /></span><h2 className="mt-4 font-semibold text-maestro-navy">Nenhuma pessoa encontrada</h2><p className="mt-1 max-w-sm text-sm text-slate-500">Ajuste a pesquisa ou limpe os filtros para visualizar outros resultados.</p><button type="button" onClick={clearAllFilters} className="mt-4 text-sm font-semibold text-maestro-teal hover:underline">Limpar pesquisa e filtros</button></div>}
          </div>

          <div className="flex flex-col items-center justify-between gap-3 border-t border-slate-200 px-5 py-4 sm:flex-row"><p className="text-sm text-slate-500">Mostrando {totalPeople ? (page - 1) * pageSize + 1 : 0}–{Math.min(page * pageSize, totalPeople)} de {totalPeople}</p><div className="flex items-center gap-3"><label className="text-sm text-slate-500">Por página <select value={pageSize} onChange={(event) => setPageSize(Number(event.target.value))} className="ml-1 rounded-md border border-slate-300 bg-white px-2 py-1.5 text-slate-700"><option>20</option><option>50</option><option>100</option></select></label><button aria-label="Página anterior" type="button" disabled={page === 1} onClick={() => setPage((value) => value - 1)} className="rounded-md border border-slate-300 p-1.5 text-slate-500 disabled:opacity-40"><ChevronLeft size={17} /></button><span className="text-sm font-medium text-slate-600">{page} de {totalPages}</span><button aria-label="Próxima página" type="button" disabled={page === totalPages} onClick={() => setPage((value) => value + 1)} className="rounded-md border border-slate-300 p-1.5 text-slate-500 disabled:opacity-40"><ChevronRight size={17} /></button></div></div>
        </div>
      </section>

      {drawer && <PersonDrawer mode={drawer} person={drawer === 'details' ? selectedPerson : form} originalProfile={selectedPerson?.profile} onClose={() => setDrawer(null)} onEdit={() => selectedPerson && openPerson(selectedPerson, 'edit')} onChange={setForm} onSubmit={savePerson} catalogs={catalogs} isSaving={isSaving} />}
      {confirmPerson && <ConfirmDialog person={confirmPerson} onCancel={() => setConfirmPerson(null)} onConfirm={() => void toggleStatus(confirmPerson)} isSaving={isSaving} />}
      {temporaryPassword && <PasswordDialog personName={selectedPerson?.name ?? form.name} password={temporaryPassword} onClose={() => setTemporaryPassword(null)} />}
    </AppShell>
  );
}

function Action({ icon: Icon, label, onClick, danger = false }: { icon: typeof Eye; label: string; onClick: () => void; danger?: boolean }) {
  return <button type="button" onClick={onClick} className={`flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-sm transition hover:bg-slate-50 ${danger ? 'text-red-600' : 'text-slate-700'}`}><Icon size={17} />{label}</button>;
}

function PersonDrawer({ mode, person, originalProfile, onClose, onEdit, onChange, onSubmit, catalogs, isSaving }: { mode: 'create' | 'edit' | 'details'; person: Person | null; originalProfile?: AccessProfile; onClose: () => void; onEdit: () => void; onChange: (person: Person) => void; onSubmit: (event: FormEvent) => void; catalogs: PeopleCatalogs; isSaving: boolean }) {
  useModalFocus(onClose);
  if (!person) return null;
  const title = mode === 'create' ? 'Cadastrar pessoa' : mode === 'edit' ? 'Editar pessoa' : 'Detalhes da pessoa';
  return <div className="fixed inset-0 z-50"><button type="button" aria-label="Fechar painel" onClick={onClose} className="absolute inset-0 bg-maestro-navy/35" /><aside role="dialog" aria-modal="true" aria-label={title} className="absolute inset-y-0 right-0 flex w-full max-w-xl flex-col bg-white shadow-2xl"><header className="flex items-start justify-between border-b border-slate-200 px-6 py-5"><div><p className="text-xs font-semibold uppercase tracking-wider text-maestro-teal">Pessoas e acessos</p><h2 className="mt-1 font-poppins text-xl font-semibold text-maestro-navy">{title}</h2></div><button type="button" aria-label="Fechar" onClick={onClose} className="rounded-lg p-2 text-slate-400 hover:bg-slate-100 hover:text-slate-700"><X size={20} /></button></header>{mode === 'details' ? <div className="flex-1 overflow-y-auto p-6"><div className="flex items-center gap-4 rounded-xl bg-slate-50 p-4"><span className="flex h-12 w-12 items-center justify-center rounded-full bg-maestro-teal/10 font-bold text-maestro-teal">{initials(person.name)}</span><div><h3 className="font-semibold text-maestro-navy">{person.name}</h3><p className="text-sm text-slate-500">{person.email}</p></div><span className={`ml-auto rounded-full px-2.5 py-1 text-xs font-semibold ${person.status === 'Ativo' ? 'bg-emerald-50 text-emerald-700' : 'bg-slate-200 text-slate-600'}`}>{person.status}</span></div><DetailSection title="Acesso" values={[['Perfil de acesso', person.profile], ['Status', person.status]]} /><DetailSection title="Informações profissionais" values={[['Empresa', person.companyName], ['Departamento', person.department], ['Cargo', person.jobTitle], ['Senioridade', person.seniority || 'Não informado'], ['Centro de custo', person.costCenter || 'Não informado'], ['Data de contratação', person.hireDate ? new Date(`${person.hireDate}T12:00:00`).toLocaleDateString('pt-BR') : 'Não informado'], ['Identificador', person.id]]} /></div> : <PersonForm mode={mode} person={person} onChange={onChange} onSubmit={onSubmit} onCancel={onClose} catalogs={catalogs} isSaving={isSaving} />}{mode === 'details' && <footer className="flex justify-end gap-3 border-t border-slate-200 px-6 py-4"><button type="button" onClick={onClose} className="h-11 rounded-lg border border-slate-300 px-5 text-sm font-semibold text-slate-600 hover:bg-slate-50">Fechar</button><button type="button" onClick={onEdit} className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white hover:bg-[#df3500]"><Pencil size={17} /> Editar pessoa</button></footer>}</aside></div>;
}

function DetailSection({ title, values }: { title: string; values: [string, string][] }) {
  return <section className="mt-7"><h3 className="border-b border-slate-200 pb-2 text-sm font-semibold text-maestro-navy">{title}</h3><dl className="mt-4 grid gap-5 sm:grid-cols-2">{values.map(([label, value]) => <div key={label}><dt className="text-xs font-medium text-slate-400">{label}</dt><dd className="mt-1 text-sm font-medium text-slate-700">{value}</dd></div>)}</dl></section>;
}

function PersonForm({ mode, person, originalProfile, onChange, onSubmit, onCancel, catalogs, isSaving }: { mode: 'create' | 'edit'; person: Person; originalProfile?: AccessProfile; onChange: (person: Person) => void; onSubmit: (event: FormEvent) => void; onCancel: () => void; catalogs: PeopleCatalogs; isSaving: boolean }) {
  const update = (field: keyof Person, value: string) => onChange({ ...person, [field]: value });
  const departments = catalogs.departamentos.filter((option) => option.empresaId === person.companyId);
  const jobTitles = catalogs.cargos.filter((option) => option.empresaId === person.companyId);
  const stableOriginalProfile = useRef(originalProfile ?? person.profile).current;
  const availableProfiles: AccessProfile[] = mode === 'create'
    ? ['Administrador', 'Colaborador']
    : stableOriginalProfile === 'Gerente'
      ? ['Gerente', 'Colaborador']
      : stableOriginalProfile === 'Administrador'
        ? ['Administrador', 'Colaborador']
        : ['Colaborador', 'Gerente', 'Administrador'];
  function changeCompany(companyId: string) {
    const company = catalogs.empresas.find((option) => option.id === companyId);
    onChange({ ...person, companyId, companyName: company?.nome ?? '', departmentId: '', department: '', jobTitleId: '', jobTitle: '' });
  }
  function changeRelated(field: 'department' | 'jobTitle', id: string, options: CatalogOption[]) {
    const option = options.find((item) => item.id === id);
    if (field === 'department') onChange({ ...person, departmentId: id, department: option?.nome ?? '' });
    else onChange({ ...person, jobTitleId: id, jobTitle: option?.nome ?? '' });
  }
  return <form onSubmit={onSubmit} className="flex min-h-0 flex-1 flex-col"><div className="flex-1 space-y-7 overflow-y-auto p-6"><section><h3 className="mb-4 text-sm font-semibold text-maestro-navy">Dados de acesso</h3><div className="space-y-4"><FormField label="Nome completo"><input required value={person.name} onChange={(event) => update('name', event.target.value)} className={fieldClass()} /></FormField><FormField label="E-mail corporativo"><input required type="email" value={person.email} onChange={(event) => update('email', event.target.value)} className={fieldClass()} /></FormField><div className="grid gap-4 sm:grid-cols-2"><FormField label="Perfil de acesso"><select required value={person.profile} onChange={(event) => update('profile', event.target.value)} className={fieldClass()}>{availableProfiles.map((profile) => <option key={profile}>{profile}</option>)}</select></FormField><FormField label="Status"><select value={person.status} onChange={(event) => update('status', event.target.value)} className={fieldClass()}><option>Ativo</option><option>Inativo</option></select></FormField></div>{person.profile === 'Administrador' && <p className="rounded-lg bg-amber-50 p-3 text-xs leading-5 text-amber-800">Este perfil poderá visualizar todos os departamentos e administrar pessoas e acessos.</p>}{person.profile === 'Gerente' && <p className="rounded-lg bg-sky-50 p-3 text-xs leading-5 text-sky-800">Este gerente poderá visualizar indicadores e pessoas do departamento selecionado.</p>}{mode === 'edit' && person.profile === 'Colaborador' && <p className="rounded-lg bg-slate-50 p-3 text-xs leading-5 text-slate-600">Ao salvar, o vínculo de gerência será removido e o acesso passará a ser somente de colaborador.</p>}</div></section><section><h3 className="mb-4 text-sm font-semibold text-maestro-navy">Informações profissionais</h3><div className="grid gap-4 sm:grid-cols-2"><FormField label="Empresa"><select required disabled={mode === 'edit'} value={person.companyId} onChange={(event) => changeCompany(event.target.value)} className={fieldClass()}><option value="">Selecione</option>{catalogs.empresas.map((option) => <option key={option.id} value={option.id}>{option.nome}</option>)}</select></FormField><FormField label="Departamento"><select required value={person.departmentId} onChange={(event) => changeRelated('department', event.target.value, departments)} className={fieldClass()}><option value="">Selecione</option>{departments.map((option) => <option key={option.id} value={option.id}>{option.nome}</option>)}</select></FormField><FormField label="Cargo"><select required value={person.jobTitleId} onChange={(event) => changeRelated('jobTitle', event.target.value, jobTitles)} className={fieldClass()}><option value="">Selecione</option>{jobTitles.map((option) => <option key={option.id} value={option.id}>{option.nome}</option>)}</select></FormField><FormField label="Senioridade"><select required value={person.seniority} onChange={(event) => update('seniority', event.target.value)} className={fieldClass()}><option value="">Selecione</option><option value="Júnior">Júnior</option><option value="Pleno">Pleno</option><option value="Sênior">Sênior</option></select></FormField><FormField label="Data de contratação"><input required type="date" value={person.hireDate} onChange={(event) => update('hireDate', event.target.value)} className={fieldClass()} /></FormField><FormField label="Centro de custo"><input value={person.costCenter} onChange={(event) => update('costCenter', event.target.value)} className={fieldClass()} /></FormField><FormField label="Identificador"><input required disabled={mode === 'edit'} value={person.id} onChange={(event) => update('id', event.target.value)} className={fieldClass()} /></FormField></div></section></div><footer className="flex justify-end gap-3 border-t border-slate-200 px-6 py-4"><button type="button" disabled={isSaving} onClick={onCancel} className="h-11 rounded-lg border border-slate-300 px-5 text-sm font-semibold text-slate-600 hover:bg-slate-50 disabled:opacity-50">Cancelar</button><button disabled={isSaving} type="submit" className="inline-flex h-11 items-center gap-2 rounded-lg bg-maestro-orange px-5 text-sm font-semibold text-white hover:bg-[#df3500] disabled:opacity-60">{isSaving && <LoaderCircle className="animate-spin" size={17} />}{mode === 'create' ? 'Cadastrar pessoa' : 'Salvar alterações'}</button></footer></form>;
}

function FormField({ label, children }: { label: string; children: React.ReactNode }) { return <label className="block text-sm font-medium text-slate-600">{label}{children}</label>; }

function ConfirmDialog({ person, onCancel, onConfirm, isSaving }: { person: Person; onCancel: () => void; onConfirm: () => void; isSaving: boolean }) {
  useModalFocus(onCancel);
  const deactivate = person.status === 'Ativo';
  return <div className="fixed inset-0 z-[60] flex items-center justify-center bg-maestro-navy/40 p-4"><div role="alertdialog" aria-modal="true" className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl"><span className={`flex h-11 w-11 items-center justify-center rounded-full ${deactivate ? 'bg-red-50 text-red-600' : 'bg-emerald-50 text-emerald-600'}`}>{deactivate ? <UserX size={22} /> : <UserCheck size={22} />}</span><h2 className="mt-4 font-poppins text-xl font-semibold text-maestro-navy">{deactivate ? 'Desativar' : 'Ativar'} {person.name}?</h2><p className="mt-2 text-sm leading-6 text-slate-500">{deactivate ? 'A pessoa não poderá mais acessar a plataforma. Seus dados e histórico serão preservados.' : 'A pessoa voltará a acessar a plataforma com seu perfil atual.'}</p>{deactivate && person.profile === 'Gerente' && <p className="mt-3 rounded-lg bg-amber-50 p-3 text-xs leading-5 text-amber-800">Atenção: o departamento {person.department} poderá ficar sem um gerente ativo.</p>}<div className="mt-6 flex justify-end gap-3"><button disabled={isSaving} type="button" onClick={onCancel} className="h-10 rounded-lg border border-slate-300 px-4 text-sm font-semibold text-slate-600 disabled:opacity-50">Cancelar</button><button disabled={isSaving} type="button" onClick={onConfirm} className={`inline-flex h-10 items-center gap-2 rounded-lg px-4 text-sm font-semibold text-white disabled:opacity-60 ${deactivate ? 'bg-red-600 hover:bg-red-700' : 'bg-maestro-teal hover:bg-maestro-navy'}`}>{isSaving && <LoaderCircle className="animate-spin" size={16} />}{deactivate ? 'Desativar' : 'Ativar'}</button></div></div></div>;
}

function PasswordDialog({ personName, password, onClose }: { personName: string; password: string; onClose: () => void }) {
  useModalFocus(onClose);
  const [copied, setCopied] = useState(false);
  return <div className="fixed inset-0 z-[70] flex items-center justify-center bg-maestro-navy/40 p-4"><div role="dialog" aria-modal="true" className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl"><span className="flex h-11 w-11 items-center justify-center rounded-full bg-maestro-teal/10 text-maestro-teal"><KeyRound size={22} /></span><h2 className="mt-4 font-poppins text-xl font-semibold text-maestro-navy">Senha temporária criada</h2><p className="mt-2 text-sm leading-6 text-slate-500">Compartilhe esta senha com {personName}. Ela é exibida somente neste momento.</p><div className="mt-4 flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 p-3"><code className="flex-1 font-semibold text-maestro-navy">{password}</code><button type="button" onClick={() => { void navigator.clipboard.writeText(password); setCopied(true); }} className="rounded-md px-3 py-1.5 text-xs font-semibold text-maestro-teal hover:bg-maestro-teal/10">{copied ? 'Copiada' : 'Copiar'}</button></div><button type="button" onClick={onClose} className="mt-6 h-11 w-full rounded-lg bg-maestro-orange text-sm font-semibold text-white hover:bg-[#df3500]">Concluir</button></div></div>;
}
