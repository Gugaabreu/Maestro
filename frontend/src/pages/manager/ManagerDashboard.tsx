import { useCallback } from 'react';
import { ScopedDashboard } from '../../components/analytics/ScopedDashboard';
import { AppShell } from '../../components/layout/AppShell';
import { getManagerDashboard, type DashboardFilters } from '../../services/dashboards';
import { useAuthStore } from '../../store/authStore';

export function ManagerDashboard() {
  const user = useAuthStore((state) => state.user);
  const load = useCallback(
    (filters: DashboardFilters, signal?: AbortSignal) => getManagerDashboard(filters, signal),
    [],
  );

  if (!user) return null;

  return (
    <AppShell user={user}>
      <ScopedDashboard
        eyebrow="Indicadores da equipe"
        title="Visão do departamento"
        description="Acompanhe os indicadores agregados do seu departamento."
        scopeLabel="Escopo definido pela sessão"
        load={load}
      />
    </AppShell>
  );
}
