import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { ApiError } from '../services/api';
import type { DashboardData, DashboardFilters } from '../services/dashboards';

export type DashboardLoader = (filters: DashboardFilters, signal?: AbortSignal) => Promise<DashboardData>;

export interface DashboardFailure {
  title: string;
  message: string;
  retry: boolean;
}

export function dashboardFailure(error: unknown, possessive = false): DashboardFailure {
  if (error instanceof ApiError && error.status === 401) {
    return {
      title: 'Sessão expirada',
      message: `Entre novamente para consultar ${possessive ? 'seus ' : 'os '}indicadores.`,
      retry: false,
    };
  }
  if (error instanceof ApiError && error.status === 403) {
    return {
      title: 'Acesso negado',
      message: possessive
        ? 'Seu perfil não possui acesso a este painel.'
        : 'Seu perfil não possui acesso a este escopo de indicadores.',
      retry: false,
    };
  }
  if (error instanceof ApiError && [400, 422].includes(error.status)) {
    return { title: 'Filtro inválido', message: error.message, retry: false };
  }
  return {
    title: 'Não foi possível carregar o painel',
    message: error instanceof ApiError ? error.message : 'O serviço está indisponível. Tente novamente.',
    retry: true,
  };
}

export function useDashboardQuery(load: DashboardLoader, filters: DashboardFilters, enabled = true) {
  const requestFilters = useMemo(() => ({ ...filters }), [filters.period, filters.referenceMonth, filters.departmentId, filters.toolId, filters.companyId]);
  const [dashboard, setDashboard] = useState<DashboardData | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [loading, setLoading] = useState(true);
  const controllerRef = useRef<AbortController | null>(null);
  const requestSequence = useRef(0);

  const loadDashboard = useCallback(async () => {
    controllerRef.current?.abort();
    const controller = new AbortController();
    controllerRef.current = controller;
    const sequence = ++requestSequence.current;

    setLoading(true);
    setError(null);
    try {
      const result = await load(requestFilters, controller.signal);
      if (!controller.signal.aborted && sequence === requestSequence.current) {
        setDashboard(result);
      }
    } catch (caughtError) {
      if (!controller.signal.aborted && sequence === requestSequence.current) {
        setDashboard(null);
        setError(caughtError);
      }
    } finally {
      if (!controller.signal.aborted && sequence === requestSequence.current) {
        setLoading(false);
      }
    }
  }, [load, requestFilters]);

  useEffect(() => {
    if (!enabled) return;
    void loadDashboard();
    return () => controllerRef.current?.abort();
  }, [loadDashboard, enabled]);

  return { dashboard, error, loading, retry: loadDashboard };
}
