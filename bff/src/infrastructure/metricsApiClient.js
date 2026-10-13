export class MetricsApiConfigurationError extends Error {
  constructor(message) {
    super(message);
    this.name = 'MetricsApiConfigurationError';
    this.status = 503;
  }
}

export class MetricsApiResponseError extends Error {
  constructor(message, status = 502) {
    super(message);
    this.name = 'MetricsApiResponseError';
    this.status = status;
  }
}

/** Adapter for the metrics API. The endpoint path is injected because SUI-356
 * is still defining/publishing its HTTP contract. */
export function createMetricsApiClient({
  baseUrl,
  dashboardPaths = {},
  fetchImplementation = fetch,
  timeoutMs = 5000,
}) {
  return {
    async getDashboard({ view, period, authorization }) {
      const dashboardPath = dashboardPaths[view];
      if (!baseUrl || !dashboardPath) {
        throw new MetricsApiConfigurationError('A API de métricas ainda não está configurada.');
      }

      let target;
      try {
        target = new URL(dashboardPath, baseUrl);
      } catch {
        throw new MetricsApiConfigurationError('A configuração da API de métricas é inválida.');
      }
      target.searchParams.set('period', period);

      let response;
      try {
        response = await fetchImplementation(target, {
          method: 'GET',
          headers: {
            Accept: 'application/json',
            Authorization: authorization,
          },
          signal: AbortSignal.timeout(timeoutMs),
        });
      } catch {
        throw new MetricsApiResponseError('A API de métricas está indisponível.', 503);
      }

      if (response.status === 401 || response.status === 403) {
        throw new MetricsApiResponseError('A API de métricas recusou a consulta.', response.status);
      }
      if (!response.ok) {
        throw new MetricsApiResponseError('Não foi possível consultar as métricas.', 502);
      }

      let body;
      try {
        body = await response.json();
      } catch {
        throw new MetricsApiResponseError('A API de métricas retornou uma resposta inválida.');
      }

      if (!body || typeof body !== 'object' || Array.isArray(body)) {
        throw new MetricsApiResponseError('A API de métricas retornou um formato incompatível.');
      }

      return body;
    },
  };
}
