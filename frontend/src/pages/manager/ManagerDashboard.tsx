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
        description="Acompanhe o uso de inteligência artificial apenas nos departamentos atribuídos ao seu perfil."
        scopeLabel="Escopo definido pela sessão"
        load={load}
        allowDepartmentFilter
      />
    </AppShell>
  );
}
