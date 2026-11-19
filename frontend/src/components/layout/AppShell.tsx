/**
 * Moldura comum das telas autenticadas.
 * Dashboard e perfil fornecem apenas seu conteúdo; este componente fornece
 * menu lateral, cabeçalho, área rolável e comportamento de logout.
 */
import { type PropsWithChildren, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { getMyProfile, profileDisplayName } from '../../services/profile';
import { endSession } from '../../services/session';
import { useAuthStore } from '../../store/authStore';
import { usePlatformCompanyStore } from '../../store/platformCompanyStore';
import { useAnalysisFilters } from '../../store/analysisFilters';
import { useCollaboratorFilters } from '../../store/collaboratorFilters';
import { useManagerFilters } from '../../store/managerFilters';
import type { AuthenticatedUser } from '../../types/auth';
import { Header } from './Header';
import { adminNavigationSections, adminSectionForPath, navigationByRole } from './navigation';
import { Sidebar } from './Sidebar';

interface AppShellProps extends PropsWithChildren {
  user: AuthenticatedUser;
}

/** Shared post-login layout. Dashboard pages provide only their own content. */
export function AppShell({ children, user }: AppShellProps) {
  const [isMobileMenuOpen, setIsMobileMenuOpen] = useState(false);
  const menuButtonRef = useRef<HTMLButtonElement>(null);
  const token = useAuthStore((state) => state.token);
  const updateUser = useAuthStore((state) => state.updateUser);
  const clearPlatformCompany = usePlatformCompanyStore((state) => state.clearCompany);
  const clearAnalysisFilters = useAnalysisFilters((state) => state.clear);
  const clearCollaboratorFilters = useCollaboratorFilters((state) => state.clear);
  const clearManagerFilters = useManagerFilters((state) => state.clear);
  const navigate = useNavigate();
  const location = useLocation();
  const adminSection = user.role === 'ADMIN' ? adminSectionForPath(location.pathname) : null;
  const items = (adminSection?.items ?? navigationByRole[user.role]).filter((item) =>
    (item.to !== '/admin/metricas' || user.accessRole === 'TENANT_ADMIN')
    && (item.to !== '/admin/dashboard' || user.accessRole === 'TENANT_ADMIN')
    && (item.to !== '/admin/oportunidades-processos' || user.accessRole === 'TENANT_ADMIN')
    && (item.to !== '/admin/pesos-ranking' || user.accessRole === 'TENANT_ADMIN')
    && (item.to !== '/admin/empresas' || user.accessRole === 'PLATFORM_ADMIN'),
  );

  useEffect(() => {
    if (!token) return;
    const controller = new AbortController();
    void getMyProfile(controller.signal).then((profile) => {
      updateUser({
        name: profileDisplayName(profile),
        avatarDataUrl: profile.avatarDataUrl,
        company: profile.empresaId
          ? { id: profile.empresaId, name: profile.empresaNome ?? profile.empresaId }
          : null,
        department: profile.departamentoId
          ? { id: profile.departamentoId, name: profile.departamentoNome ?? profile.departamentoId }
          : null,
      });
    }).catch(() => {
      // A tela atual continua utilizável se o resumo do perfil estiver indisponível.
    });
    return () => controller.abort();
  }, [token, updateUser]);

  async function handleLogout() {
    await endSession();
    clearPlatformCompany();
    clearAnalysisFilters();
    clearCollaboratorFilters();
    clearManagerFilters();
    navigate('/login', { replace: true });
  }

  return (
    <div className="flex h-screen h-dvh w-full overflow-hidden bg-[rgb(242,242,241)]">
      <Sidebar
        items={items}
        sectionTitle={adminSection?.label}
        sectionDescription={adminSection?.description}
        analysisCompanyId={user.accessRole === 'TENANT_ADMIN' && adminSection?.id === 'analytics' ? user.company?.id : undefined}
        collaboratorScope={user.role === 'COLLABORATOR' && user.company?.id ? `${user.company.id}:${user.id}` : undefined}
        managerScope={user.role === 'MANAGER' && user.company?.id ? `${user.company.id}:${user.id}` : undefined}
        isMobileOpen={isMobileMenuOpen}
        onClose={() => setIsMobileMenuOpen(false)}
      />
      <div className="flex min-w-0 flex-1 flex-col">
        <Header
          user={user}
          menuButtonRef={menuButtonRef}
          onOpenMenu={() => setIsMobileMenuOpen(true)}
          onLogout={handleLogout}
          sectionTabs={user.role === 'ADMIN' ? adminNavigationSections : undefined}
          activeSectionId={adminSection?.id}
          onSectionChange={(section) => navigate(section.defaultTo)}
        />
        <main className="flex-1 overflow-y-auto bg-[rgb(242,242,241)] p-5 sm:p-7 lg:p-8">{children}</main>
      </div>
    </div>
  );
}
