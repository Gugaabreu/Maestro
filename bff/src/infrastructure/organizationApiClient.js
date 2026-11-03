export class OrganizationApiConfigurationError extends Error {
  constructor(message) {
    super(message);
    this.name = 'OrganizationApiConfigurationError';
    this.status = 503;
  }
}

export class OrganizationApiResponseError extends Error {
  constructor(message, status = 502) {
    super(message);
    this.name = 'OrganizationApiResponseError';
    this.status = status;
  }
}

/** Encaminha somente as operações de empresas previstas para o moderador. */
export function createOrganizationApiClient({
  baseUrl,
  fetchImplementation = fetch,
  timeoutMs = 5000,
}) {
  let origin;
  try {
    const parsed = new URL(baseUrl);
    if (!['http:', 'https:'].includes(parsed.protocol) || parsed.username || parsed.password) {
      throw new Error('invalid');
    }
    origin = parsed.origin;
  } catch {
    throw new OrganizationApiConfigurationError('A configuração da API organizacional é inválida.');
  }

  return {
    async request({ method, companyId, body, authorization }) {
      const path = companyId === undefined
        ? '/api/v1/empresas'
        : `/api/v1/empresas/${encodeURIComponent(companyId)}`;
      return requestPath({ path, method, body, authorization });
    },
    async requestAdmin({ path, search = '', method, body, authorization }) {
      if (!isAllowedAdminPath(path)) {
        throw new OrganizationApiConfigurationError('A rota administrativa não está autorizada no BFF.');
      }
      return requestPath({ path, search, method, body, authorization });
    },
  };

  async function requestPath({ path, search = '', method, body, authorization }) {
      const target = new URL(path, origin);
      if (target.origin !== origin) {
        throw new OrganizationApiConfigurationError('A configuração da API organizacional é inválida.');
      }
      target.search = search;

      const headers = { Accept: 'application/json', Authorization: authorization };
      if (body !== undefined) headers['Content-Type'] = 'application/json';

      let response;
      try {
        response = await fetchImplementation(target, {
          method,
          headers,
          ...(body === undefined ? {} : { body: JSON.stringify(body) }),
          signal: AbortSignal.timeout(timeoutMs),
        });
      } catch {
        throw new OrganizationApiResponseError('A API organizacional está indisponível.', 503);
      }

      if (response.status === 204) return { status: 204, body: null };
      if (response.status === 401 || response.status === 403) {
        throw new OrganizationApiResponseError(
          response.status === 401 ? 'Autenticação obrigatória.' : 'Você não tem permissão para esta operação.',
          response.status,
        );
      }
      if (response.status === 404) {
        throw new OrganizationApiResponseError('Empresa não encontrada.', 404);
      }
      if (response.status === 400 || response.status === 409 || response.status === 422) {
        let detail;
        try { detail = (await response.json())?.detail; } catch { /* resposta sem detalhe seguro */ }
        throw new OrganizationApiResponseError(
          typeof detail === 'string' ? detail : 'Não foi possível validar os dados da empresa.',
          response.status,
        );
      }
      if (!response.ok) {
        throw new OrganizationApiResponseError('Não foi possível concluir a operação de empresas.');
      }

      try {
        return { status: response.status, body: await response.json() };
      } catch {
        throw new OrganizationApiResponseError('A API organizacional retornou uma resposta inválida.');
      }
  }
}

function isAllowedAdminPath(path) {
  return /^\/api\/v1\/admin\/(?:pessoas(?:\/(?:catalogos|[^/]{1,64}\/[^/]{1,64}(?:\/(?:status|senha))?)?)?|departamentos(?:\/(?:catalogos|[^/]{1,64}\/[^/]{1,64}(?:\/status)?)?)?)$/.test(path)
    || /^\/api\/v1\/empresas\/[^/]{1,64}\/(?:gerentes|cargos)(?:\/[^/]{1,64})?$/.test(path);
}
