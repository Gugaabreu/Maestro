import { createServer as createHttpServer } from 'node:http';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { createGetDashboard, DashboardRequestError } from './application/getDashboard.js';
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

function sendJson(response, status, body) {
  response.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    'X-Content-Type-Options': 'nosniff',
  });
  response.end(JSON.stringify(body));
}

export function createRequestHandler({ metricsApi } = {}) {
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

  return async (request, response) => {
    const requestUrl = new URL(request.url ?? '/', 'http://bff.local');

    if (request.method === 'GET' && requestUrl.pathname === '/health') {
      sendJson(response, 200, { status: 'UP' });
      return;
    }

    const view = DASHBOARD_VIEWS.get(requestUrl.pathname);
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
