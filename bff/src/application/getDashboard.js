import { parseDashboardPeriod } from '../domain/dashboardPeriod.js';

const ALLOWED_QUERY_PARAMETERS = new Set(['period']);

export class DashboardRequestError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.name = 'DashboardRequestError';
    this.status = status;
  }
}

/**
 * Returns a dashboard for the authenticated role. Identity and organization
 * scope are intentionally never accepted as query input: the metrics API
 * derives them from the forwarded access token.
 */
export function createGetDashboard(metricsApi, view) {
  return async function getDashboard({ searchParams, authorization }) {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new DashboardRequestError('Autenticação obrigatória.', 401);
    }

    for (const key of searchParams.keys()) {
      if (!ALLOWED_QUERY_PARAMETERS.has(key)) {
        throw new DashboardRequestError(`Filtro não permitido: ${key}.`);
      }
    }

    const values = searchParams.getAll('period');
    if (values.length > 1) {
      throw new DashboardRequestError('Informe somente um período.', 400);
    }

    const period = parseDashboardPeriod(values[0] ?? 'BIMONTHLY');
    if (!period) {
      throw new DashboardRequestError('Período inválido.', 400);
    }

    return metricsApi.getDashboard({ view, period, authorization });
  };
}
