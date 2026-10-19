import { ShieldAlert } from 'lucide-react';
import { useCallback } from 'react';
import { ScopedDashboard } from '../../components/analytics/ScopedDashboard';
import { AppShell } from '../../components/layout/AppShell';
import { getAdminDashboard, type DashboardPeriod } from '../../services/dashboards';
import { useAuthStore } from '../../store/authStore';

export function AdminDashboard() {
  const user = useAuthStore((state) => state.user);
  const load = useCallback(
    (period: DashboardPeriod, signal?: AbortSignal) => getAdminDashboard({ period }, signal),
    [],
  );

  if (!user) return null;

  return (
    <AppShell user={user}>
      {user.accessRole === 'PLATFORM_ADMIN' ? (
        <section className="mx-auto max-w-[1400px] pb-10">
          <p className="text-sm font-semibold text-maestro-teal">Administração da plataforma</p>
          <h1 className="mt-1 font-poppins text-3xl font-semibold tracking-tight text-maestro-navy">Visão geral</h1>
          <div role="status" className="mt-7 rounded-2xl border border-amber-200 bg-amber-50 p-6">
            <ShieldAlert className="text-amber-700" size={22} aria-hidden="true" />
            <h2 className="mt-3 text-sm font-semibold text-amber-950">Selecione uma empresa pelo fluxo privilegiado</h2>
            <p className="mt-1 max-w-2xl text-sm leading-6 text-amber-900">
              A consulta global não usa a rota do administrador de empresa. O acesso entre empresas só será habilitado pelo fluxo auditado da API de métricas.
            </p>
          </div>
        </section>
      ) : (
        <ScopedDashboard
          eyebrow="Indicadores da empresa"
          title="Visão geral"
          description="Acompanhe o uso de inteligência artificial nos departamentos da sua empresa."
          scopeLabel="Somente sua empresa"
          load={load}
        />
      )}
    </AppShell>
  );
}
