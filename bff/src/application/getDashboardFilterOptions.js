import { DashboardRequestError } from './getDashboard.js';

const ALLOWED_QUERY_PARAMETERS = new Set(['companyId']);

function readSingleParameter(searchParams, name) {
  const values = searchParams.getAll(name);
  if (values.length > 1) throw new DashboardRequestError(`Informe somente um valor para ${name}.`);
  return values[0];
}

export function createGetDashboardFilterOptions(metricsApi, { allowCompanySelection = false } = {}) {
  return async function getDashboardFilterOptions({ searchParams, authorization }) {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new DashboardRequestError('Autenticação obrigatória.', 401);
    }
    for (const key of searchParams.keys()) {
      if (!ALLOWED_QUERY_PARAMETERS.has(key) || (key === 'companyId' && !allowCompanySelection)) {
        throw new DashboardRequestError(`Filtro não permitido: ${key}.`);
      }
    }
    const companyId = allowCompanySelection ? readSingleParameter(searchParams, 'companyId') : undefined;
    if (allowCompanySelection && (!companyId?.trim() || companyId.length > 64)) {
      throw new DashboardRequestError('Selecione uma empresa válida.');
    }
    return metricsApi.getDashboardFilterOptions({ authorization, companyId });
  };
}
