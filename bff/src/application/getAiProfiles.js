import { DashboardRequestError } from './getDashboard.js';
import { dashboardPeriodRanges } from '../domain/dashboardPeriod.js';

export function createGetAiProfiles(api, { now, mode, recommendations = false }) {
  return async function getAiProfiles({ searchParams, authorization }) {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new DashboardRequestError('Autenticação obrigatória.', 401);
    }

    for (const key of searchParams.keys()) {
      if (key !== 'period' && !(key === 'companyId' && mode === 'platform-admin')) {
        throw new DashboardRequestError(`Filtro não permitido: ${key}.`);
      }
      if (searchParams.getAll(key).length !== 1) {
        throw new DashboardRequestError(`Informe somente um valor para ${key}.`);
      }
    }

    const companyId = searchParams.get('companyId');
    if (mode === 'platform-admin' && (!companyId?.trim() || companyId.length > 64)) {
      throw new DashboardRequestError('Selecione uma empresa válida.');
    }
    const period = searchParams.get('period')
      ?? dashboardPeriodRanges('MONTHLY', now()).current.inicio.slice(0, 10);
    const consulta = { authorization, companyId, period, own: mode === 'collaborator' };
    return recommendations
      ? api.getAiRecommendations({ ...consulta, manager: mode === 'manager' })
      : api.getAiProfiles(consulta);
  };
}
