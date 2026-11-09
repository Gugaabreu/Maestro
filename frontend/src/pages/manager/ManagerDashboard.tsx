import { useCallback, useState } from 'react';
import { DepartmentRankingPanel } from '../../components/analytics/DepartmentRankingPanel';
import { AiUsageProfilePanel } from '../../components/analytics/AiUsageProfilePanel';
import { ScopedDashboard } from '../../components/analytics/ScopedDashboard';
import { AppShell } from '../../components/layout/AppShell';
import { getManagerDashboard, getManagerDashboardFilterOptions, type DashboardFilters, type DashboardPeriod } from '../../services/dashboards';
import { useAuthStore } from '../../store/authStore';

export function ManagerDashboard() {
  const user = useAuthStore((state) => state.user);
  const [period, setPeriod] = useState<DashboardPeriod>('BIMONTHLY');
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
        loadFilterOptions={getManagerDashboardFilterOptions}
        selectedPeriod={period}
        onPeriodChange={setPeriod}
        exportContext={{
          view: 'Dashboard gerencial',
          scope: 'Departamento autorizado pela sessão',
          companyId: user.company?.id,
          companyName: user.company?.name,
        }}
      />
      {user.company?.id && <AiUsageProfilePanel key={user.id} mode="manager" companyId={user.company.id} />}
      <DepartmentRankingPanel mode="manager" period={period} />
    </AppShell>
  );
}
