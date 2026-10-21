export class CompanyRequestError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.name = 'CompanyRequestError';
    this.status = status;
  }
}

const METHODS = new Set(['GET', 'POST', 'PUT', 'DELETE']);

export function createManageCompanies(organizationApi) {
  return async function manageCompanies({ method, companyId, body, authorization }) {
    if (!authorization || !/^Bearer\s+\S+$/i.test(authorization)) {
      throw new CompanyRequestError('Autenticação obrigatória.', 401);
    }
    if (!METHODS.has(method)) throw new CompanyRequestError('Método não permitido.', 405);
    if (method === 'GET' || method === 'DELETE') {
      if (body !== undefined) throw new CompanyRequestError('Esta operação não aceita corpo.');
    } else if (!body || typeof body !== 'object' || Array.isArray(body)) {
      throw new CompanyRequestError('Envie os dados da empresa em formato JSON.');
    }
    if (method === 'PUT' && !companyId) {
      throw new CompanyRequestError('Identificador da empresa obrigatório.');
    }
    if (companyId !== undefined && (companyId.length > 64 || /[\\/]/.test(companyId))) {
      throw new CompanyRequestError('Identificador da empresa inválido.');
    }
    return organizationApi.request({ method, companyId, body, authorization });
  };
}
