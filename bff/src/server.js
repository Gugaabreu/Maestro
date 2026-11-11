import { createServer as createHttpServer } from 'node:http';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { createGetDashboard, DashboardRequestError } from './application/getDashboard.js';
import { createGetAiProfiles } from './application/getAiProfiles.js';
import { createDashboardClock } from './domain/dashboardPeriod.js';
import { createGetDashboardFilterOptions } from './application/getDashboardFilterOptions.js';
import { createGetRanking, createRankingWeights, RankingRequestError } from './application/getRanking.js';
import { createManageCompanies, CompanyRequestError } from './application/manageCompanies.js';
import {
  AdminOrganizationRequestError,
  createManageAdminOrganization,
} from './application/manageAdminOrganization.js';
import {
  createOrganizationApiClient,
  OrganizationApiConfigurationError,
  OrganizationApiResponseError,
} from './infrastructure/organizationApiClient.js';
import {
  createMetricsApiClient,
  MetricsApiConfigurationError,
  MetricsApiResponseError,
} from './infrastructure/metricsApiClient.js';

const DASHBOARD_PATHS = [
  '/api/bff/dashboards/collaborator',
  '/api/bff/dashboards/manager',
  '/api/bff/dashboards/company-admin',
  '/api/bff/dashboards/platform-admin',
];

class RequestBodyError extends Error {
  constructor(message, status) {
    super(message);
    this.name = 'RequestBodyError';
    this.status = status;
  }
}

function sendJson(response, status, body) {
  response.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
  });
  response.end(JSON.stringify(body));
}

export function createRequestHandler({ metricsApi, organizationApi: organizationApiOverride, now } = {}) {
  const dashboardNow = now ?? createDashboardClock(process.env.BFF_DASHBOARD_REFERENCE_DATE);
  const apiClient = metricsApi ?? createMetricsApiClient({
    baseUrl: process.env.METRICS_API_BASE_URL,
  });
  const dashboardQueries = new Map(DASHBOARD_PATHS.map((path) => [path, createGetDashboard(apiClient, {
    now: dashboardNow,
    allowCompanySelection: path === '/api/bff/dashboards/platform-admin',
  })]));
  for (const path of DASHBOARD_PATHS) {
    const mode = path.split('/').at(-1);
    dashboardQueries.set(`${path}/ai-profiles`, createGetAiProfiles(apiClient, {
      now: dashboardNow, mode,
    }));
    dashboardQueries.set(`${path}/ai-recommendations`, createGetAiProfiles(apiClient, {
      now: dashboardNow, mode, recommendations: true,
    }));
  }
  dashboardQueries.set('/api/bff/dashboards/company-admin/process-opportunities', ({ searchParams, authorization }) => {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new DashboardRequestError('Autenticação obrigatória.', 401);
    }
    if (searchParams.size > 0) throw new DashboardRequestError('Filtro não permitido.');
    return apiClient.getProcessDiagnostic({ authorization });
  });
  const recurrencePath = '/api/bff/dashboards/company-admin/recurrence-opportunities';
  function queryRecurrence({ searchParams, authorization, contextId }) {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new DashboardRequestError('Autenticação obrigatória.', 401);
    }
    const periods = searchParams.getAll('period');
    if (searchParams.size !== periods.length || periods.length > 1
      || (contextId !== undefined && !/^[a-f0-9]{64}$/.test(contextId))) {
      throw new DashboardRequestError('Filtro não permitido.');
    }
    return apiClient.getRecurrenceOpportunities({ authorization, period: periods[0], contextId });
  }

  dashboardQueries.set(recurrencePath, queryRecurrence);
  const dashboardFilterQueries = new Map(DASHBOARD_PATHS.map((path) => [`${path}/filters`, createGetDashboardFilterOptions(apiClient, {
    allowCompanySelection: path === '/api/bff/dashboards/platform-admin',
  })]));
  const rankingQueries = new Map([
    ['/api/bff/ranking/manager', createGetRanking(apiClient, { now, allowDepartment: false })],
    ['/api/bff/ranking/company-admin', createGetRanking(apiClient, { now, allowDepartment: true })],
  ]);
  const rankingWeights = createRankingWeights(apiClient);
  const organizationApi = organizationApiOverride ?? createOrganizationApiClient({
    baseUrl: process.env.BACKEND_API_BASE_URL ?? 'http://localhost:8080',
  });
  const manageCompanies = createManageCompanies(organizationApi);
  const manageAdminOrganization = createManageAdminOrganization(organizationApi);

  return async (request, response) => {
    const requestUrl = new URL(request.url ?? '/', 'http://bff.local');

    if (request.method === 'GET' && requestUrl.pathname === '/health') {
      sendJson(response, 200, { status: 'UP' });
      return;
    }

    const isAdminOrganizationRoute = ['/api/bff/admin/people', '/api/bff/admin/departments']
      .some((prefix) => requestUrl.pathname === prefix || requestUrl.pathname.startsWith(`${prefix}/`))
      || /^\/api\/bff\/admin\/companies\/[^/]+\/(?:managers|job-roles)(?:\/[^/]+)?$/.test(requestUrl.pathname);
    if (isAdminOrganizationRoute) {
      try {
        const body = ['POST', 'PUT', 'PATCH'].includes(request.method) ? await readJsonBody(request) : undefined;
        const result = await manageAdminOrganization({
          pathname: requestUrl.pathname,
          searchParams: requestUrl.searchParams,
          method: request.method,
          body,
          authorization: request.headers.authorization,
        });
        if (result.status === 204) {
          response.writeHead(204, { 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
          response.end();
        } else {
          sendJson(response, result.status, result.body);
        }
      } catch (error) {
        const status = Number.isInteger(error?.status) ? error.status : 500;
        const safeMessage = error instanceof AdminOrganizationRequestError
          || error instanceof OrganizationApiConfigurationError
          || error instanceof OrganizationApiResponseError
          || error instanceof RequestBodyError
          ? error.message
          : 'Não foi possível concluir a operação administrativa.';
        const code = status === 401 ? 'UNAUTHORIZED'
          : status === 403 ? 'FORBIDDEN'
            : status === 404 ? 'NOT_FOUND'
              : status === 409 ? 'CONFLICT'
                : status === 400 ? 'INVALID_REQUEST'
                  : status === 413 ? 'PAYLOAD_TOO_LARGE'
                    : status === 503 ? 'UPSTREAM_UNAVAILABLE'
                      : 'ADMIN_OPERATION_ERROR';
        sendJson(response, status, { code, message: safeMessage });
      }
      return;
    }

    const companiesCollection = requestUrl.pathname === '/api/bff/admin/companies';
    const companyMatch = requestUrl.pathname.match(/^\/api\/bff\/admin\/companies\/([^/]+)$/);
    let companyId;
    try {
      companyId = companyMatch ? decodeURIComponent(companyMatch[1]) : undefined;
    } catch {
      sendJson(response, 400, { code: 'INVALID_REQUEST', message: 'Identificador da empresa inválido.' });
      return;
    }

    if (companiesCollection || companyMatch) {
      if (requestUrl.search) {
        sendJson(response, 400, { code: 'INVALID_REQUEST', message: 'Esta operação não aceita filtros por URL.' });
        return;
      }
      const supported = companiesCollection
        ? ['GET', 'POST'].includes(request.method)
        : ['GET', 'PUT', 'DELETE'].includes(request.method);
      if (!supported) {
        sendJson(response, 405, { code: 'METHOD_NOT_ALLOWED', message: 'Método não permitido.' });
        return;
      }
      try {
        const body = ['POST', 'PUT'].includes(request.method) ? await readJsonBody(request) : undefined;
        const result = await manageCompanies({
          method: request.method,
          companyId,
          body,
          authorization: request.headers.authorization,
        });
        if (result.status === 204) {
          response.writeHead(204, { 'Cache-Control': 'no-store', 'X-Content-Type-Options': 'nosniff' });
          response.end();
        } else {
          sendJson(response, result.status, result.body);
        }
      } catch (error) {
        const status = Number.isInteger(error?.status) ? error.status : 500;
        const safeMessage = error instanceof CompanyRequestError
          || error instanceof OrganizationApiConfigurationError
          || error instanceof OrganizationApiResponseError
          || error instanceof RequestBodyError
          ? error.message
          : 'Não foi possível concluir a operação de empresas.';
        const codeByStatus = new Map([
          [400, 'INVALID_REQUEST'],
          [401, 'UNAUTHORIZED'],
          [403, 'FORBIDDEN'],
          [404, 'NOT_FOUND'],
          [409, 'CONFLICT'],
          [413, 'PAYLOAD_TOO_LARGE'],
          [503, 'UPSTREAM_UNAVAILABLE'],
        ]);
        const code = codeByStatus.get(status) ?? 'COMPANY_OPERATION_ERROR';
        sendJson(response, status, { code, message: safeMessage });
      }
      return;
    }

    const rankingQuery = rankingQueries.get(requestUrl.pathname);
    const isRankingWeightsRoute = requestUrl.pathname === '/api/bff/ranking/company-admin/weights';
    if (rankingQuery || isRankingWeightsRoute) {
      try {
        let result;
        if (rankingQuery) {
          if (request.method !== 'GET') throw new RankingRequestError('Método não permitido.', 405);
          result = await rankingQuery({ searchParams: requestUrl.searchParams, authorization: request.headers.authorization });
        } else {
          if (requestUrl.search) throw new RankingRequestError('Esta operação não aceita filtros por URL.');
          if (!['GET', 'PUT'].includes(request.method)) throw new RankingRequestError('Método não permitido.', 405);
          const body = request.method === 'PUT' ? await readJsonBody(request) : undefined;
          result = await rankingWeights({ method: request.method, authorization: request.headers.authorization, body });
        }
        sendJson(response, 200, result);
      } catch (error) {
        const status = Number.isInteger(error?.status) ? error.status : 500;
        const safeMessage = error instanceof RankingRequestError
          || error instanceof MetricsApiConfigurationError
          || error instanceof MetricsApiResponseError
          || error instanceof RequestBodyError
          ? error.message
          : 'Não foi possível concluir a operação de ranking.';
        const code = status === 401 ? 'UNAUTHORIZED'
          : status === 403 ? 'FORBIDDEN'
            : status === 400 ? 'INVALID_REQUEST'
              : status === 405 ? 'METHOD_NOT_ALLOWED'
                : status === 413 ? 'PAYLOAD_TOO_LARGE'
                : status === 503 ? 'UPSTREAM_UNAVAILABLE'
                  : 'RANKING_ERROR';
        sendJson(response, status, { code, message: safeMessage });
      }
      return;
    }

    const dashboardFilterQuery = dashboardFilterQueries.get(requestUrl.pathname);
    if (dashboardFilterQuery) {
      if (request.method !== 'GET') {
        sendJson(response, 405, { code: 'METHOD_NOT_ALLOWED', message: 'Método não permitido.' });
        return;
      }
      try {
        sendJson(response, 200, await dashboardFilterQuery({
          searchParams: requestUrl.searchParams,
          authorization: request.headers.authorization,
        }));
      } catch (error) {
        const status = Number.isInteger(error?.status) ? error.status : 500;
        const safeMessage = error instanceof DashboardRequestError
          || error instanceof MetricsApiConfigurationError
          || error instanceof MetricsApiResponseError
          ? error.message
          : 'Não foi possível carregar os filtros autorizados.';
        const code = status === 401 ? 'UNAUTHORIZED'
          : status === 403 ? 'FORBIDDEN'
            : status === 400 ? 'INVALID_REQUEST'
              : status === 503 ? 'UPSTREAM_UNAVAILABLE'
                : 'DASHBOARD_FILTERS_ERROR';
        sendJson(response, status, { code, message: safeMessage });
      }
      return;
    }

    const recurrenceDetail = requestUrl.pathname.startsWith(`${recurrencePath}/`)
      ? requestUrl.pathname.slice(recurrencePath.length + 1)
      : undefined;
    const dashboardQuery = dashboardQueries.get(requestUrl.pathname)
      ?? (recurrenceDetail && !recurrenceDetail.includes('/')
        ? (options) => queryRecurrence({ ...options, contextId: recurrenceDetail })
        : undefined);
    if (request.method !== 'GET' || !dashboardQuery) {
      sendJson(response, 404, { code: 'NOT_FOUND', message: 'Recurso não encontrado.' });
      return;
    }

    try {
      const dashboard = await dashboardQuery({
        searchParams: requestUrl.searchParams,
        authorization: request.headers.authorization,
      });
      sendJson(response, 200, dashboard);
    } catch (error) {
      const status = Number.isInteger(error?.status) ? error.status : 500;
      const safeMessage = error instanceof DashboardRequestError
        || error instanceof MetricsApiConfigurationError
        || error instanceof MetricsApiResponseError
        ? error.message
        : 'Não foi possível carregar o dashboard.';
      const code = status === 401 ? 'UNAUTHORIZED'
        : status === 403 ? 'FORBIDDEN'
          : status === 400 ? 'INVALID_REQUEST'
            : status === 404 ? 'NOT_FOUND'
              : status === 503 ? 'UPSTREAM_UNAVAILABLE'
                : 'DASHBOARD_ERROR';
      sendJson(response, status, { code, message: safeMessage });
    }
  };
}

async function readJsonBody(request) {
  const chunks = [];
  let totalBytes = 0;
  for await (const chunk of request) {
    const bytes = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
    totalBytes += bytes.length;
    if (totalBytes > 65536) {
      throw new RequestBodyError('O corpo da requisição excede o limite permitido.', 413);
    }
    chunks.push(bytes);
  }
  try {
    return JSON.parse(Buffer.concat(chunks).toString('utf8'));
  } catch {
    throw new RequestBodyError('Envie um JSON válido.', 400);
  }
}

export function createServer(options) {
  return createHttpServer(createRequestHandler(options));
}

if (process.argv[1] && fileURLToPath(import.meta.url) === resolve(process.argv[1])) {
  const port = Number(process.env.PORT ?? 3000);
  const server = createServer();
  server.listen(port, '0.0.0.0', () => {
    process.stdout.write(`MAESTRO BFF listening on port ${port}\n`);
  });
}
