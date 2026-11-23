import { useCallback, useEffect, useState } from 'react';
import { Building2, LoaderCircle } from 'lucide-react';
import { ScopedDashboard } from '../../components/analytics/ScopedDashboard';
import { AiUsageProfilePanel } from '../../components/analytics/AiUsageProfilePanel';
import { AdminHomeOverview } from '../../components/analytics/AdminHomeOverview';
import { AppShell } from '../../components/layout/AppShell';
import { MaestroMicrolearning } from '../../components/learning/MaestroMicrolearning';
import { dashboardFailure } from '../../hooks/useDashboardQuery';
import { ApiError } from '../../services/api';
import {
  getAdminDashboard, getAdminDashboardFilterOptions, getPlatformAdminDashboard,
  getPlatformAdminDashboardFilterOptions, type DashboardFilterOption, type DashboardFilters,
} from '../../services/dashboards';
import { getPeopleCatalogs, type CatalogOption } from '../../services/people';
import { useAuthStore } from '../../store/authStore';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';

function errorMessage(error: unknown) {
  return error instanceof ApiError ? error.message : 'O serviço está indisponível.';
}

function useAuthorizedDepartments(companyId: string | undefined, enabled: boolean) {
  const [departments, setDepartments] = useState<DashboardFilterOption[]>([]);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!enabled) {
      setDepartments([]);
      setError('');
      return;
    }
    const controller = new AbortController();
    setError('');
    getPeopleCatalogs(controller.signal, companyId).then((catalogs) => {
      if (!controller.signal.aborted) {
        setDepartments(catalogs.departamentos.map((department) => ({ id: department.id, name: department.nome })));
      }
    }).catch((caught: unknown) => {
      if (!controller.signal.aborted) {
        setDepartments([]);
        setError(errorMessage(caught));
      }
    });
    return () => controller.abort();
  }, [companyId, enabled]);

  return { departments, error };
}

function PlatformAdminDashboard() {
  const user = useAuthStore((state) => state.user);
  const [companies, setCompanies] = useState<CatalogOption[]>([]);
  const selectedCompany = usePlatformCompanyStore((state) => state.selectedCompany);
  const selectCompany = usePlatformCompanyStore((state) => state.selectCompany);
  const selectedCompanyId = selectedCompany?.id ?? '';
  const [loadingCompanies, setLoadingCompanies] = useState(true);
  const [companiesError, setCompaniesError] = useState<unknown>(null);
  const authorizedDepartments = useAuthorizedDepartments(selectedCompanyId || undefined, Boolean(selectedCompanyId));

  useEffect(() => {
    const controller = new AbortController();
    getPeopleCatalogs(controller.signal).then((catalogs) => {
      if (controller.signal.aborted) return;
      setCompanies(catalogs.empresas);
      const currentSelection = usePlatformCompanyStore.getState().selectedCompany;
      if (currentSelection && !catalogs.empresas.some((company) => company.id === currentSelection.id)) {
        selectCompany(null);
      }
    }).catch((error: unknown) => {
      if (!controller.signal.aborted) setCompaniesError(error);
    }).finally(() => {
      if (!controller.signal.aborted) setLoadingCompanies(false);
    });
    return () => controller.abort();
  }, [selectCompany]);

  const load = useCallback(
    (filters: DashboardFilters, signal?: AbortSignal) => selectedCompanyId
      ? getPlatformAdminDashboard({ ...filters, companyId: selectedCompanyId }, signal)
      : Promise.reject(new Error('Selecione uma empresa para consultar os indicadores.')),
    [selectedCompanyId],
  );
  const loadFilterOptions = useCallback(
    (signal?: AbortSignal) => getPlatformAdminDashboardFilterOptions(selectedCompanyId, signal),
    [selectedCompanyId],
  );

  if (!user) return null;
  const failure = companiesError ? dashboardFailure(companiesError) : null;

  return (
    <AppShell user={user}>
      <section className="mx-auto max-w-[1400px] pb-10">
        <header>
          <p className="text-sm font-semibold text-maestro-teal">Administração da plataforma</p>
          <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Visão geral</h1>
          <p className="mt-2 max-w-3xl text-sm leading-6 text-slate-500">
            Consulte indicadores de qualquer empresa. O backend confirma seu acesso privilegiado e registra cada consulta.
          </p>
        </header>

        <div className="mt-7 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
          <label htmlFor="platform-company" className="flex items-center gap-2 text-sm font-semibold text-maestro-navy">
            <Building2 size={18} className="text-maestro-teal" aria-hidden="true" /> Empresa
          </label>
          {loadingCompanies ? (
            <div role="status" className="mt-3 flex items-center gap-2 text-sm text-slate-500">
              <LoaderCircle size={17} className="animate-spin" aria-hidden="true" /> Carregando empresas autorizadas
            </div>
          ) : failure ? (
            <div role="alert" className="mt-3 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
              <p className="font-semibold">{failure.title}</p><p className="mt-1">{failure.message}</p>
            </div>
          ) : companies.length === 0 ? (
            <p role="status" className="mt-3 text-sm text-slate-500">Nenhuma empresa disponível para consulta.</p>
          ) : (
            <select id="platform-company" value={selectedCompanyId} onChange={(event) => {
              const company = companies.find((item) => item.id === event.target.value);
              selectCompany(company ? { id: company.id, name: company.nome } : null);
            }}
              className="mt-2 min-h-11 w-full max-w-xl rounded-lg border border-slate-200 bg-white px-3 text-sm text-slate-700">
              <option value="">Selecione uma empresa</option>
              {companies.map((company) => <option key={company.id} value={company.id}>{company.nome}</option>)}
            </select>
          )}
        </div>

        {selectedCompanyId && !loadingCompanies && !failure && companies.some((company) => company.id === selectedCompanyId) && (
          <div className="mt-6">
            <ScopedDashboard
              key={selectedCompanyId}
              eyebrow="Indicadores da empresa selecionada"
              title={companies.find((company) => company.id === selectedCompanyId)?.nome ?? 'Visão geral'}
              description="Os indicadores são consultados pela API de métricas para a empresa selecionada."
              scopeLabel="Acesso global autorizado pelo backend"
              load={load}
              loadFilterOptions={loadFilterOptions}
              departmentOptions={authorizedDepartments.departments}
              departmentOptionsError={authorizedDepartments.error}
              exportContext={{
                view: 'Dashboard do administrador da plataforma',
                scope: 'Empresa selecionada por administrador da plataforma',
                companyId: selectedCompanyId,
                companyName: companies.find((company) => company.id === selectedCompanyId)?.nome,
              }}
            />
            <AiUsageProfilePanel key={user.id} mode="platform-admin" companyId={selectedCompanyId} />
          </div>
        )}
      </section>
    </AppShell>
  );
}

export function AdminDashboard() {
  const user = useAuthStore((state) => state.user);

  if (!user) return null;
  if (user.accessRole === 'PLATFORM_ADMIN') return <PlatformAdminDashboard />;

  return (
    <AppShell user={user}>
      <AdminHomeOverview companyId={user.company?.id ?? ''} aprendizado={user.accessRole === 'TENANT_ADMIN' && user.company?.id
        ? <MaestroMicrolearning key={user.company.id + ':' + user.id} tela="PAINEL_ADMIN" caminhoCatalogo="/admin/aprendizado" apresentacao="organica" />
        : undefined} />
    </AppShell>
  );
}
