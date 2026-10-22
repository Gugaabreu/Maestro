import { apiRequest } from './api';

export type BackendAccessProfile = 'TENANT_ADMIN' | 'MANAGER' | 'COLLABORATOR' | 'TENANT_USER';

export interface PersonRecord {
  id: string;
  empresaId: string;
  empresaNome: string;
  nomeCompleto: string;
  email: string;
  perfil: BackendAccessProfile;
  departamentoId: string;
  departamentoNome: string;
  cargoId: string | null;
  cargoNome: string;
  senioridade: string;
  dataContratacao: string;
  centroCusto: string | null;
  ativo: boolean;
}

export interface PeoplePage {
  itens: PersonRecord[];
  total: number;
  pagina: number;
  tamanho: number;
  totalPaginas: number;
}

export interface CatalogOption {
  id: string;
  nome: string;
  empresaId: string;
}

export interface PeopleCatalogs {
  empresas: CatalogOption[];
  departamentos: CatalogOption[];
  cargos: CatalogOption[];
}

export interface PeopleFilters {
  nome?: string;
  empresas?: string[];
  perfis?: BackendAccessProfile[];
  departamentos?: string[];
  cargos?: string[];
  ativo?: boolean;
  pagina: number;
  tamanho: number;
  ordenarPor: 'nome' | 'perfil' | 'departamento' | 'cargo' | 'status';
  crescente: boolean;
}

export interface SavePersonRequest {
  id: string;
  empresaId: string;
  departamentoId: string;
  cargoId: string;
  senioridade: string;
  dataContratacao: string;
  centroCusto: string;
  nomeCompleto: string;
  email: string;
  senha?: string;
  perfil: BackendAccessProfile;
  ativo: boolean;
}

function appendMany(params: URLSearchParams, name: string, values?: string[]) {
  values?.forEach((value) => params.append(name, value));
}

export function listPeople(filters: PeopleFilters, signal?: AbortSignal) {
  const params = new URLSearchParams({
    pagina: String(filters.pagina),
    tamanho: String(filters.tamanho),
    ordenarPor: filters.ordenarPor,
    crescente: String(filters.crescente),
  });
  if (filters.nome) params.set('nome', filters.nome);
  if (filters.ativo !== undefined) params.set('ativo', String(filters.ativo));
  appendMany(params, 'perfil', filters.perfis);
  appendMany(params, 'empresa', filters.empresas);
  appendMany(params, 'departamento', filters.departamentos);
  appendMany(params, 'cargo', filters.cargos);
  return apiRequest<PeoplePage>(`/api/bff/admin/people?${params}`, { signal });
}

export function getPeopleCatalogs(signal?: AbortSignal, companyId?: string) {
  const params = companyId ? `?empresa=${encodeURIComponent(companyId)}` : '';
  return apiRequest<PeopleCatalogs>(`/api/bff/admin/people/catalogs${params}`, { signal });
}

export function createPerson(request: SavePersonRequest) {
  return apiRequest('/api/bff/admin/people', {
    method: 'POST',
    body: JSON.stringify(request),
  });
}

export function updatePerson(empresaId: string, personId: string, request: SavePersonRequest) {
  return apiRequest(`/api/bff/admin/people/${encodeURIComponent(empresaId)}/${encodeURIComponent(personId)}`, {
    method: 'PUT',
    body: JSON.stringify(request),
  });
}

export function promotePersonToManager(empresaId: string, personId: string, principal = false) {
  return apiRequest(`/api/bff/admin/companies/${encodeURIComponent(empresaId)}/managers`, {
    method: 'POST',
    body: JSON.stringify({ funcionarioId: personId, principal }),
  });
}

export function demoteManagerToCollaborator(empresaId: string, personId: string) {
  return apiRequest(`/api/bff/admin/companies/${encodeURIComponent(empresaId)}/managers/${encodeURIComponent(personId)}`, {
    method: 'DELETE',
  });
}

export function updatePersonStatus(empresaId: string, personId: string, ativo: boolean) {
  return apiRequest(`/api/bff/admin/people/${encodeURIComponent(empresaId)}/${encodeURIComponent(personId)}/status`, {
    method: 'PATCH',
    body: JSON.stringify({ ativo }),
  });
}

export function resetPersonPassword(empresaId: string, personId: string, senha: string) {
  return apiRequest(`/api/bff/admin/people/${encodeURIComponent(empresaId)}/${encodeURIComponent(personId)}/password`, {
    method: 'PATCH',
    body: JSON.stringify({ senha }),
  });
}
