import { dashboardPeriodRanges, parseDashboardPeriod } from '../domain/dashboardPeriod.js';

const ALLOWED_QUERY_PARAMETERS = new Set(['period', 'referenceMonth', 'departmentId', 'toolId', 'companyId']);

export class DashboardRequestError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.name = 'DashboardRequestError';
    this.status = status;
  }
}

function readSingleParameter(searchParams, name) {
  const values = searchParams.getAll(name);
  if (values.length > 1) throw new DashboardRequestError(`Informe somente um valor para ${name}.`);
  return values[0];
}

function readFilters(searchParams, allowCompanySelection) {
  for (const key of searchParams.keys()) {
    if (!ALLOWED_QUERY_PARAMETERS.has(key) || (key === 'companyId' && !allowCompanySelection)) {
      throw new DashboardRequestError(`Filtro não permitido: ${key}.`);
    }
  }

  const periodValue = readSingleParameter(searchParams, 'period') ?? 'BIMONTHLY';
  const period = parseDashboardPeriod(periodValue);
  if (!period) throw new DashboardRequestError('Período inválido. Use MONTHLY, BIMONTHLY, QUARTERLY ou SEMESTERLY.');
  const referenceMonth = readSingleParameter(searchParams, 'referenceMonth');

  const departmentId = readSingleParameter(searchParams, 'departmentId');
  const toolId = readSingleParameter(searchParams, 'toolId');
  const companyId = allowCompanySelection ? readSingleParameter(searchParams, 'companyId') : undefined;
  for (const [name, value] of [['departmentId', departmentId], ['toolId', toolId]]) {
    if (value !== undefined && (!value.trim() || value.length > 64)) {
      throw new DashboardRequestError(`Filtro ${name} inválido.`);
    }
  }
  if (allowCompanySelection && (!companyId?.trim() || companyId.length > 64)) {
    throw new DashboardRequestError('Selecione uma empresa válida.');
  }
  return { period, referenceMonth, filters: { departmentId, toolId }, companyId };
}

/** Identity and tenant authorization remain the backend's responsibility. */
export function createGetDashboard(metricsApi, { now = () => new Date(), allowCompanySelection = false } = {}) {
  return async function getDashboard({ searchParams, authorization }) {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new DashboardRequestError('Autenticação obrigatória.', 401);
    }

    const { period, referenceMonth, filters, companyId } = readFilters(searchParams, allowCompanySelection);
    if (filters.toolId) {
      const options = await metricsApi.getDashboardFilterOptions({ authorization, companyId });
      if (!options.tools.some((tool) => tool.id === filters.toolId)) {
        throw new DashboardRequestError('A ferramenta informada não pertence ao escopo autorizado.', 403);
      }
    }
    let ranges;
    try { ranges = dashboardPeriodRanges(period, now(), referenceMonth); }
    catch (error) { throw new DashboardRequestError(error.message); }
    const [current, previous] = await Promise.all([
      metricsApi.getMetrics({ authorization, range: ranges.current, filters, companyId }),
      metricsApi.getMetrics({ authorization, range: ranges.previous, filters, companyId }),
    ]);

    const currentById = new Map(current.metricas.map((metric) => [metric.metricId, metric]));
    const previousById = new Map(previous.metricas.map((metric) => [metric.metricId, metric]));
    const metricIds = [...new Set([...currentById.keys(), ...previousById.keys()])].sort();

    return {
      period,
      formulaVersion: current.formulaVersion,
      previousFormulaVersion: previous.formulaVersion,
      currentPeriod: current.periodo,
      previousPeriod: previous.periodo,
      metrics: metricIds.map((metricId) => ({
        metricId,
        atual: currentById.get(metricId) ?? null,
        anterior: previousById.get(metricId) ?? null,
      })),
    };
  };
}
