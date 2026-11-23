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

export function createRecurrenceSettings(metricsApi) {
  return async function recurrenceSettings({ method, authorization, body }) {
    authorizedRequest(authorization);
    if (method === 'GET') return metricsApi.getRecurrenceSettings({ authorization });
    if (method !== 'PUT') throw new RankingRequestError('Método não permitido.', 405);
    const validKeys = ['minimoChamadas', 'custoCriacaoSolucaoUsd', 'reducaoEsperadaPercentual'];
    if (!body || typeof body !== 'object' || Array.isArray(body)
      || Object.keys(body).some((key) => !validKeys.includes(key))
      || !Number.isInteger(body.minimoChamadas) || body.minimoChamadas < 1 || body.minimoChamadas > 100000
      || !(body.custoCriacaoSolucaoUsd == null || (typeof body.custoCriacaoSolucaoUsd === 'number' && Number.isFinite(body.custoCriacaoSolucaoUsd) && body.custoCriacaoSolucaoUsd >= 0))
      || !(body.reducaoEsperadaPercentual == null || (typeof body.reducaoEsperadaPercentual === 'number' && Number.isFinite(body.reducaoEsperadaPercentual) && body.reducaoEsperadaPercentual > 0 && body.reducaoEsperadaPercentual <= 100))) {
      throw new RankingRequestError('Revise o limite e as premissas econômicas informadas.');
    }
    return metricsApi.saveRecurrenceSettings({ authorization, settings: body });
  };
}

export function createRecurrenceSimulation(metricsApi) {
  return async function recurrenceSimulation({ method, authorization, searchParams, body }) {
    authorizedRequest(authorization);
    if (method !== 'POST') throw new RankingRequestError('Método não permitido.', 405);
    const period = single(searchParams, 'period');
    if (searchParams.size !== 1 || !/^\d{4}-(0[1-9]|1[0-2])-01$/.test(period ?? '')) {
      throw new RankingRequestError('Informe um mês de referência válido.');
    }
    if (!body || typeof body !== 'object' || Array.isArray(body)
      || Object.keys(body).some((key) => !['minimoChamadas', 'custoCriacaoSolucaoUsd', 'reducaoEsperadaPercentual'].includes(key))
      || !Number.isInteger(body.minimoChamadas) || body.minimoChamadas < 1 || body.minimoChamadas > 100000) {
      throw new RankingRequestError('Informe um limite entre 1 e 1.000.000 de chamadas.');
    }
    if (!(body.custoCriacaoSolucaoUsd == null || (typeof body.custoCriacaoSolucaoUsd === 'number'
      && Number.isFinite(body.custoCriacaoSolucaoUsd) && body.custoCriacaoSolucaoUsd >= 0))
      || !(body.reducaoEsperadaPercentual == null || (typeof body.reducaoEsperadaPercentual === 'number'
        && Number.isFinite(body.reducaoEsperadaPercentual) && body.reducaoEsperadaPercentual > 0
        && body.reducaoEsperadaPercentual <= 100))) {
      throw new RankingRequestError('Revise as premissas econômicas informadas.');
    }
    return metricsApi.simulateRecurrence({ authorization, period, minimoChamadas: body.minimoChamadas,
      custoCriacaoSolucaoUsd: body.custoCriacaoSolucaoUsd ?? null,
      reducaoEsperadaPercentual: body.reducaoEsperadaPercentual ?? null });
  };
}
