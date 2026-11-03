export class AdminOrganizationRequestError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.name = 'AdminOrganizationRequestError';
    this.status = status;
  }
}

const QUERY_KEYS = {
  people: new Set(['nome', 'empresa', 'perfil', 'departamento', 'cargo', 'ativo', 'pagina', 'tamanho', 'ordenarPor', 'crescente']),
  departments: new Set(['nome', 'empresa', 'gerente', 'ativo', 'pagina', 'tamanho', 'ordenarPor', 'crescente']),
};

export function createManageAdminOrganization(organizationApi) {
  return async function manageAdminOrganization({ pathname, searchParams, method, body, authorization }) {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new AdminOrganizationRequestError('Autenticação obrigatória.', 401);
    }

    const endpoint = resolveEndpoint(pathname, method);
    const allowedQueryKeys = QUERY_KEYS[endpoint.resource] ?? new Set();
    for (const key of searchParams.keys()) {
      if (!allowedQueryKeys.has(key)) {
        throw new AdminOrganizationRequestError('Filtro não permitido para esta operação.');
      }
    }
    if (searchParams.getAll('empresa').length > 1) {
      throw new AdminOrganizationRequestError('Selecione somente uma empresa por vez.');
    }
    if (endpoint.resource === 'managers' && [...searchParams.keys()].length > 0) {
      throw new AdminOrganizationRequestError('Esta operação não aceita filtros por URL.');
    }

    const writesBody = ['POST', 'PUT', 'PATCH'].includes(method);
    if (writesBody && (!body || typeof body !== 'object' || Array.isArray(body))) {
      throw new AdminOrganizationRequestError('Envie os dados em formato JSON.');
    }
    if (!writesBody && body !== undefined) {
      throw new AdminOrganizationRequestError('Esta operação não aceita corpo.');
    }

    return organizationApi.requestAdmin({
      path: endpoint.path,
      search: searchParams.toString(),
      method,
      body,
      authorization,
    });
  };
}

function resolveEndpoint(pathname, method) {
  const routes = [
    { resource: 'jobRoles', pattern: /^\/api\/bff\/admin\/companies\/([^/]+)\/job-roles$/, methods: ['POST'], build: (companyId) => `/api/v1/empresas/${safeId(companyId)}/cargos` },
    { resource: 'jobRoles', pattern: /^\/api\/bff\/admin\/companies\/([^/]+)\/job-roles\/([^/]+)$/, methods: ['PUT'], build: (companyId, id) => `/api/v1/empresas/${safeId(companyId)}/cargos/${safeId(id)}` },
    { resource: 'people', pattern: /^\/api\/bff\/admin\/people$/, methods: ['GET', 'POST'], path: '/api/v1/admin/pessoas' },
    { resource: 'people', pattern: /^\/api\/bff\/admin\/people\/catalogs$/, methods: ['GET'], path: '/api/v1/admin/pessoas/catalogos' },
    { resource: 'people', pattern: /^\/api\/bff\/admin\/people\/([^/]+)\/([^/]+)$/, methods: ['PUT'], build: (a, b) => `/api/v1/admin/pessoas/${safeId(a)}/${safeId(b)}` },
    { resource: 'people', pattern: /^\/api\/bff\/admin\/people\/([^/]+)\/([^/]+)\/(status|password)$/, methods: ['PATCH'], build: (a, b, action) => `/api/v1/admin/pessoas/${safeId(a)}/${safeId(b)}/${action === 'password' ? 'senha' : 'status'}` },
    { resource: 'departments', pattern: /^\/api\/bff\/admin\/departments$/, methods: ['GET', 'POST'], path: '/api/v1/admin/departamentos' },
    { resource: 'departments', pattern: /^\/api\/bff\/admin\/departments\/catalogs$/, methods: ['GET'], path: '/api/v1/admin/departamentos/catalogos' },
    { resource: 'departments', pattern: /^\/api\/bff\/admin\/departments\/([^/]+)\/([^/]+)$/, methods: ['GET', 'PUT'], build: (a, b) => `/api/v1/admin/departamentos/${safeId(a)}/${safeId(b)}` },
    { resource: 'departments', pattern: /^\/api\/bff\/admin\/departments\/([^/]+)\/([^/]+)\/status$/, methods: ['PATCH'], build: (a, b) => `/api/v1/admin/departamentos/${safeId(a)}/${safeId(b)}/status` },
    { resource: 'managers', pattern: /^\/api\/bff\/admin\/companies\/([^/]+)\/managers$/, methods: ['GET', 'POST'], build: (companyId) => `/api/v1/empresas/${safeId(companyId)}/gerentes` },
    { resource: 'managers', pattern: /^\/api\/bff\/admin\/companies\/([^/]+)\/managers\/([^/]+)$/, methods: ['GET', 'PUT', 'DELETE'], build: (companyId, managerId) => `/api/v1/empresas/${safeId(companyId)}/gerentes/${safeId(managerId)}` },
  ];

  for (const route of routes) {
    const match = pathname.match(route.pattern);
    if (!match) continue;
    if (!route.methods.includes(method)) {
      throw new AdminOrganizationRequestError('Método não permitido.', 405);
    }
    return {
      resource: route.resource,
      path: route.path ?? route.build(...match.slice(1)),
    };
  }
  throw new AdminOrganizationRequestError('Recurso administrativo não encontrado.', 404);
}

function safeId(encodedId) {
  let id;
  try { id = decodeURIComponent(encodedId); }
  catch { throw new AdminOrganizationRequestError('Identificador inválido.'); }
  if (!id || id.length > 64 || /[\\/]/.test(id)) {
    throw new AdminOrganizationRequestError('Identificador inválido.');
  }
  return encodeURIComponent(id);
}
