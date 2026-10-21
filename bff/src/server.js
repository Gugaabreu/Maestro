import { createServer as createHttpServer } from 'node:http';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { createGetDashboard, DashboardRequestError } from './application/getDashboard.js';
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

const DASHBOARD_VIEWS = new Map([
  ['/api/bff/dashboards/collaborator', 'collaborator'],
  ['/api/bff/dashboards/manager', 'manager'],
  ['/api/bff/dashboards/company-admin', 'company-admin'],
]);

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

export function createRequestHandler({ metricsApi, organizationApi: organizationApiOverride } = {}) {
  const apiClient = metricsApi ?? createMetricsApiClient({
    baseUrl: process.env.METRICS_API_BASE_URL,
    dashboardPaths: {
      collaborator: process.env.METRICS_API_COLLABORATOR_PATH,
      manager: process.env.METRICS_API_MANAGER_PATH,
      'company-admin': process.env.METRICS_API_COMPANY_ADMIN_PATH,
    },
  });
  const dashboardQueries = new Map(
    [...DASHBOARD_VIEWS.entries()].map(([path, view]) => [path, createGetDashboard(apiClient, view)]),
  );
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

    const view = DASHBOARD_VIEWS.get(requestUrl.pathname);
    const isAdminOrganizationRoute = ['/api/bff/admin/people', '/api/bff/admin/departments']
      .some((prefix) => requestUrl.pathname === prefix || requestUrl.pathname.startsWith(`${prefix}/`))
      || /^\/api\/bff\/admin\/companies\/[^/]+\/managers(?:\/[^/]+)?$/.test(requestUrl.pathname);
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

    if (request.method !== 'GET' || !view) {
      sendJson(response, 404, { code: 'NOT_FOUND', message: 'Recurso não encontrado.' });
      return;
    }

    try {
      const dashboard = await dashboardQueries.get(requestUrl.pathname)({
        searchParams: requestUrl.searchParams,
        authorization: request.headers.authorization,
      });
      // The upstream owns the response contract and its data provenance. Do not
      // label the data here because the BFF cannot tell whether it is synthetic.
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
