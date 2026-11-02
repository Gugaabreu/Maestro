import { dashboardPeriodRanges, parseDashboardPeriod } from '../domain/dashboardPeriod.js';

export class RankingRequestError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.name = 'RankingRequestError';
    this.status = status;
  }
}

function single(searchParams, key) {
  const values = searchParams.getAll(key);
  if (values.length > 1) throw new RankingRequestError(`Informe somente um valor para ${key}.`);
  return values[0];
}

function authorizedRequest(authorization) {
  if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
    throw new RankingRequestError('Autenticação obrigatória.', 401);
  }
}

export function createGetRanking(metricsApi, { now = () => new Date(), allowDepartment = false } = {}) {
  return async function getRanking({ searchParams, authorization }) {
    authorizedRequest(authorization);
    for (const key of searchParams.keys()) {
      if (!['period', 'referenceMonth', ...(allowDepartment ? ['departmentId'] : [])].includes(key)) {
        throw new RankingRequestError(`Filtro não permitido: ${key}.`);
      }
    }
    const period = parseDashboardPeriod(single(searchParams, 'period') ?? 'BIMONTHLY');
    if (!period) throw new RankingRequestError('Período inválido.');
    const departmentId = allowDepartment ? single(searchParams, 'departmentId') : undefined;
    if (allowDepartment && (!departmentId?.trim() || departmentId.length > 64)) {
      throw new RankingRequestError('Selecione um departamento válido para consultar o ranking.');
    }
    let ranges;
    try { ranges = dashboardPeriodRanges(period, now(), single(searchParams, 'referenceMonth')); }
    catch (error) { throw new RankingRequestError(error.message); }
    return metricsApi.getRanking({ authorization, range: ranges.current, departmentId });
  };
}

export function createRankingWeights(metricsApi) {
  return async function rankingWeights({ method, authorization, body }) {
    authorizedRequest(authorization);
    if (method === 'GET') return metricsApi.getRankingWeights({ authorization });
    if (method !== 'PUT') throw new RankingRequestError('Método não permitido.', 405);
    if (!body || typeof body !== 'object' || Array.isArray(body)
      || ![body.met03, body.met04, body.met09].every((value) => Number.isInteger(value) && value >= 1 && value <= 5)
      || Object.keys(body).some((key) => !['met03', 'met04', 'met09'].includes(key))) {
      throw new RankingRequestError('Informe os pesos MET-03, MET-04 e MET-09 como números de 1 a 5.');
    }
    return metricsApi.saveRankingWeights({ authorization, weights: body });
  };
}
